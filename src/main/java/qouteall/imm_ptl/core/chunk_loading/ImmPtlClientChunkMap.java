package qouteall.imm_ptl.core.chunk_loading;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.apache.commons.lang3.Validate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.compat.SampPhysicsInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.q_misc_util.my_util.SignalArged;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Vanilla use a 2D array to store the chunk references on client and cannot store the chunks that are far from player.
 * This use map to store the chunk references, to eliminate such limitation.
 * (Two maps, one for main thread and one for other threads)
 */
@Environment(EnvType.CLIENT)
@IPVanillaCopy
public class ImmPtlClientChunkMap extends ClientChunkCache {
    private static final Logger LOGGER = LogManager.getLogger();
    
    // the most chunk accesses are from the main thread,
    // so we use two maps to reduce synchronization.
    // the main thread accesses this map, without synchronization
    protected final Long2ObjectOpenHashMap<LevelChunk> chunkMapForMainThread =
        new Long2ObjectOpenHashMap<>();
    // other threads read this map, with synchronization
    protected final Long2ObjectOpenHashMap<LevelChunk> chunkMapForOtherThreads =
        new Long2ObjectOpenHashMap<>();
    
    public final Thread mainThread;
    
    // The most recent main thread lookup.
    // Biome sampling asks for the same chunk many times in a row.
    private long lastLookupKey;
    private LevelChunk lastLookupChunk;
    
    // The vanilla render pipeline reads these sets to learn which chunks are loaded
    // and which sections are empty. Vanilla fills them inside its private storage,
    // which this class bypasses, so they are maintained here.
    // The extractor flips them once per frame.
    // A flip swaps in new sets instead of clearing the old ones.
    // The outer view and a same-dimension portal view each extract once per frame,
    // and the occlusion graph may apply the sets of an earlier extraction after a later flip.
    private LongOpenHashSet addedEmptySectionSet = new LongOpenHashSet();
    private LongOpenHashSet removedEmptySectionSet = new LongOpenHashSet();
    private LongOpenHashSet addedLoadedChunkSet = new LongOpenHashSet();
    private LongOpenHashSet removedLoadedChunkSet = new LongOpenHashSet();
    
    public static final SignalArged<LevelChunk> clientChunkLoadSignal = new SignalArged<>();
    public static final SignalArged<LevelChunk> clientChunkUnloadSignal = new SignalArged<>();
    
    public ImmPtlClientChunkMap(ClientLevel clientWorld, int loadDistance) {
        super(clientWorld, 1);
        // the chunk array is unused. make it small by passing 1 as load distance to super constructor
        
        mainThread = ((IEMinecraftClient) Minecraft.getInstance()).ip_getRunningThread();
    }
    
    @Override
    public void drop(ChunkPos chunkPos) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
//        LOGGER.info("unload {} {}", level, chunkPos);
        
        LevelChunk chunk = chunkMapForMainThread.get(chunkPos.pack());
        if (chunk != null) {
            modifyChunkMap(chunkMap -> {
                chunkMap.remove(chunkPos.pack());
            });
            
            trackChunkRemoved(chunk);
            
            LevelExtractor extractor = ClientWorldLoader.WORLD_EXTRACTOR_MAP.get(level.dimension());
            if (extractor != null) {
                ((IELevelExtractor) extractor).ip_onChunkUnloaded(chunkPos.x(), chunkPos.z());
            }
            
            O_O.postClientChunkUnloadEvent(chunk);
            this.level.unload(chunk);
            SodiumInterface.invoker.onClientChunkUnloaded(level, chunkPos.x(), chunkPos.z());
            clientChunkUnloadSignal.emit(chunk);
        }
    }
    
    public <T> T readChunkMap(Function<Long2ObjectOpenHashMap<LevelChunk>, T> func) {
        if (Thread.currentThread() == mainThread) {
            return func.apply(chunkMapForMainThread);
        }
        else {
            synchronized (chunkMapForOtherThreads) {
                return func.apply(chunkMapForOtherThreads);
            }
        }
    }
    
    public void modifyChunkMap(Consumer<Long2ObjectOpenHashMap<LevelChunk>> func) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        lastLookupChunk = null;
        func.accept(chunkMapForMainThread);
        synchronized (chunkMapForOtherThreads) {
            func.accept(chunkMapForOtherThreads);
        }
    }
    
    @Override
    public LevelChunk getChunk(int x, int z, ChunkStatus chunkStatus, boolean create) {

        long key = ChunkPos.pack(x, z);
        
        if (Thread.currentThread() == mainThread) {
            LevelChunk lastChunk = lastLookupChunk;
            if (lastChunk != null && lastLookupKey == key) {
                return lastChunk;
            }
            
            LevelChunk chunk = chunkMapForMainThread.get(key);
            if (chunk != null) {
                lastLookupKey = key;
                lastLookupChunk = chunk;
                return chunk;
            }
            
            return getMissingChunk(x, z, chunkStatus, create);
        }
        
        synchronized (chunkMapForOtherThreads) {
            LevelChunk chunk = chunkMapForOtherThreads.get(key);
            if (chunk != null) {
                return chunk;
            }
        }
        
        return getMissingChunk(x, z, chunkStatus, create);
    }
    
    private LevelChunk getMissingChunk(int x, int z, ChunkStatus chunkStatus, boolean create) {
        if (SampPhysicsInterface.invoker.isPodChunk(level, x, z)) {
            return super.getChunk(x, z, chunkStatus, create);
        }
        
        return create ? this.emptyChunk : null;
    }
    
    public boolean isChunkLoaded(int x, int z) {
        return readChunkMap(chunkMap -> {
            return chunkMap.containsKey(ChunkPos.pack(x, z));
        });
    }
    
    @Override
    public void replaceBiomes(int x, int z, FriendlyByteBuf friendlyByteBuf) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
        if (SampPhysicsInterface.invoker.isPodChunk(level, x, z)) {
            super.replaceBiomes(x, z, friendlyByteBuf);
            return;
        }
        
        long chunkPosLong = ChunkPos.pack(x, z);
        
        LevelChunk worldChunk = chunkMapForMainThread.get(chunkPosLong);
        ChunkPos chunkPos = new ChunkPos(x, z);
        if (worldChunk == null) {
            LOGGER.error("Trying to replace biomes for missing chunk {} {}", x, z);
        }
        else {
            worldChunk.replaceBiomes(friendlyByteBuf);
        }
    }
    
    @Override
    public LevelChunk replaceWithPacketData(
        int x, int z,
        ClientboundLevelChunkPacketData chunkData
    ) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
        if (SampPhysicsInterface.invoker.isPodChunk(level, x, z)) {
            return super.replaceWithPacketData(x, z, chunkData);
        }
        
        long chunkPosLong = ChunkPos.pack(x, z);
        LevelChunk worldChunk = chunkMapForMainThread.get(chunkPosLong);
        if (worldChunk == null) {
            worldChunk = new LevelChunk(this.level, new ChunkPos(x, z));
            loadChunkDataFromPacket(chunkData, worldChunk);
            
            LevelChunk worldChunkToPut = worldChunk; // lambda can only capture effectively final variables
            modifyChunkMap(chunkMap -> {
                chunkMap.put(chunkPosLong, worldChunkToPut);
            });
            trackChunkAdded(worldChunk);
        }
        else {
            loadChunkDataFromPacket(chunkData, worldChunk);
            refreshEmptySections(worldChunk);
        }
        
        this.level.onChunkLoaded(new ChunkPos(x, z));
        O_O.postClientChunkLoadEvent(worldChunk);
        SodiumInterface.invoker.onClientChunkLoaded(level, x, z);
        clientChunkLoadSignal.emit(worldChunk);
        
//        LOGGER.info("load {} {} {}", level, x, z);
        
        return worldChunk;
    }
    
    /**
     * {@link net.minecraft.core.IdMap#byIdOrThrow(int)}
     * {@link net.minecraft.world.level.chunk.LinearPalette#read(FriendlyByteBuf)}
     */
    private void loadChunkDataFromPacket(
        ClientboundLevelChunkPacketData chunkData,
        LevelChunk worldChunk
    ) {
        try {
            worldChunk.replaceWithPacketData(worldChunk.getPos().x(), worldChunk.getPos().z(), chunkData);
        }
        catch (Exception e) {
            LOGGER.error(
                "Error deserializing chunk packet {} {}",
                worldChunk.getLevel().dimension().identifier(),
                worldChunk.getPos(),
                e
            );
            CHelper.printChat(
                Component
                    .literal("Failed to deserialize chunk packet. %s %s %s".formatted(
                        worldChunk.getLevel().dimension().identifier(),
                        worldChunk.getPos().x(), worldChunk.getPos().z()
                    ))
                    .append(Component.literal(" Report issue:"))
                    .append(McHelper.getLinkText(O_O.getIssueLink()))
                    .withStyle(ChatFormatting.RED)
            );
            
            throw new RuntimeException(e);
        }
    }
    
    public List<LevelChunk> getCopiedChunkList() {
        return readChunkMap((chunkMap) -> {
            return Arrays.asList(chunkMap.values().toArray(new LevelChunk[0]));
        });
    }
    
    private void markSectionEmpty(long sectionNode) {
        removedEmptySectionSet.remove(sectionNode);
        addedEmptySectionSet.add(sectionNode);
    }
    
    private void markSectionNotEmpty(long sectionNode) {
        addedEmptySectionSet.remove(sectionNode);
        removedEmptySectionSet.add(sectionNode);
    }
    
    private void refreshEmptySections(LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            long sectionNode = SectionPos.asLong(
                chunkPos.x(), chunk.getSectionYFromSectionIndex(i), chunkPos.z()
            );
            if (sections[i].hasOnlyAir()) {
                markSectionEmpty(sectionNode);
            }
            else {
                markSectionNotEmpty(sectionNode);
            }
        }
    }
    
    private void trackChunkAdded(LevelChunk chunk) {
        long chunkNode = chunk.getPos().pack();
        removedLoadedChunkSet.remove(chunkNode);
        addedLoadedChunkSet.add(chunkNode);
        refreshEmptySections(chunk);
    }
    
    private void trackChunkRemoved(LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        long chunkNode = chunkPos.pack();
        addedLoadedChunkSet.remove(chunkNode);
        removedLoadedChunkSet.add(chunkNode);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            markSectionEmpty(SectionPos.asLong(
                chunkPos.x(), chunk.getSectionYFromSectionIndex(i), chunkPos.z()
            ));
        }
    }
    
    @Override
    public void onSectionEmptinessChanged(int sectionX, int sectionY, int sectionZ, boolean empty) {
        // Chunks that are not in the map yet are covered by trackChunkAdded.
        if (Thread.currentThread() != mainThread || !isChunkLoaded(sectionX, sectionZ)) {
            return;
        }
        
        long sectionNode = SectionPos.asLong(sectionX, sectionY, sectionZ);
        if (empty) {
            markSectionEmpty(sectionNode);
        }
        else {
            markSectionNotEmpty(sectionNode);
        }
    }
    
    @Override
    public LongOpenHashSet addedEmptySections() {
        return addedEmptySectionSet;
    }
    
    @Override
    public LongOpenHashSet removedEmptySections() {
        return removedEmptySectionSet;
    }
    
    @Override
    public LongOpenHashSet addedLoadedChunks() {
        return addedLoadedChunkSet;
    }
    
    @Override
    public LongOpenHashSet removedLoadedChunks() {
        return removedLoadedChunkSet;
    }
    
    @Override
    public void flipUpdateTrackingSets() {
        addedEmptySectionSet = new LongOpenHashSet();
        removedEmptySectionSet = new LongOpenHashSet();
        addedLoadedChunkSet = new LongOpenHashSet();
        removedLoadedChunkSet = new LongOpenHashSet();
    }
    
    @Override
    public void updateViewCenter(int x, int z) {
        // do nothing
    }
    
    @Override
    public void updateViewRadius(int r) {
        // do nothing
    }
    
    @Override
    public String gatherStats() {
        return "Client Chunks (ImmPtl) " + getLoadedChunksCount();
    }
    
    @Override
    public int getLoadedChunksCount() {
        return readChunkMap(chunkMap -> {
            return chunkMap.size();
        });
    }
    
    @Override
    public void onLightUpdate(LightLayer lightType, SectionPos chunkSectionPos) {
        ClientWorldLoader.getWorldExtractor(level.dimension())
            .setSectionDirty(chunkSectionPos.x(), chunkSectionPos.y(), chunkSectionPos.z());
    }
    
}
