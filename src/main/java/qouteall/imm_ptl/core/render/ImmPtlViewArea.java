package qouteall.imm_ptl.core.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher.RenderChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.compat.IPSableCompat;
import qouteall.imm_ptl.core.compat.sable_compatibility.SableInterface;
import qouteall.imm_ptl.core.ducks.IERenderSection;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.GcMonitor;
import qouteall.q_misc_util.Helper;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.function.LongConsumer;

@Environment(EnvType.CLIENT)
public class ImmPtlViewArea extends ViewArea {
    
    public static class Column {
        public long mark = 0;
        public RenderChunk[] chunks;
        
        public Column(RenderChunk[] chunks) {
            this.chunks = chunks;
        }
    }
    
    public static class Preset {
        public final RenderChunk[] data;
        public long lastActiveTime = 0;
        
        public Preset(
            RenderChunk[] data
        ) {
            this.data = data;
        }
    }
    
    private final ChunkRenderDispatcher factory;
    private final Long2ObjectOpenHashMap<Column> columnMap = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Preset> presets = new Long2ObjectOpenHashMap<>();
    private Preset currentPreset = null;
    
    // Recycled sections. A RenderChunk owns 4 VertexBuffers (4 VAO + 4 VBO) created eagerly in its
    // constructor, so creating one is expensive. Vanilla never creates sections after load (it just
    // setOrigin()s them). Reusing them here keeps portal view areas from hitting glGenVertexArrays.
    private final ArrayDeque<RenderChunk> sectionPool = new ArrayDeque<>();
    
    public final int minSectionY;
    public final int endSectionY;
    
    private boolean isAlive = true;
    
    public static void init() {
        ImmPtlClientChunkMap.clientChunkUnloadSignal.connect(section -> {
            ResourceKey<Level> dimension = section.getLevel().dimension();
            
            LevelRenderer worldRenderer = ClientWorldLoader.WORLD_RENDERER_MAP.get(dimension);
            
            if (worldRenderer != null) {
                ViewArea viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                    immPtlViewArea.onChunkUnload(section.getPos().x, section.getPos().z);
                }
            }
        });
        
        IPGlobal.POST_CLIENT_TICK_EVENT.register(() -> {
            if (ClientWorldLoader.getIsInitialized()) {
                for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                    LevelRenderer worldRenderer =
                        ClientWorldLoader.getWorldRenderer(world.dimension());
                    ViewArea viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                    if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                        immPtlViewArea.tick();
                    }
                }
            }
        });
    }
    
    public ImmPtlViewArea(
        ChunkRenderDispatcher sectionBuilder,
        Level world,
        int r,
        LevelRenderer worldRenderer
    ) {
        super(sectionBuilder, world, r, worldRenderer);
        factory = sectionBuilder;
        
        int cacheSize = this.chunkGridSizeX * this.chunkGridSizeY * this.chunkGridSizeZ;
        if (IPGlobal.cacheGlBuffer) {
            cacheSize = cacheSize / 10;
        }
        
        minSectionY = McHelper.getMinSectionY(world);
        endSectionY = McHelper.getMaxSectionYExclusive(world);
    }
    
    @Override
    protected void createChunks(ChunkRenderDispatcher sectionBuilder_1) {
        // WorldRenderer#reload() reads its size
        int num = this.chunkGridSizeX * this.chunkGridSizeY * this.chunkGridSizeZ;
        chunks = new RenderChunk[num];
    }
    
    @Override
    public void releaseAllBuffers() {
        Set<RenderChunk> allActiveBuiltChunks = getAllActiveBuiltChunks();
        allActiveBuiltChunks.forEach(
            RenderChunk::releaseBuffers
        );
        columnMap.clear();
        presets.clear();
        
        sectionPool.forEach(RenderChunk::releaseBuffers);
        sectionPool.clear();
        
        isAlive = false;
    }
    
    /**
     * It will only be called during vanilla outer world rendering
     * Won't be called in portal rendering
     * In {@link net.minecraft.client.renderer.SectionOcclusionGraph#initializeQueueForFullUpdate(Camera, Queue)} it reads the RenderChunks in another thread.
     */
    @Override
    public void repositionCamera(double playerX, double playerZ) {
        Minecraft.getInstance().getProfiler().push("built_section_storage");
        
        int cameraBlockX = Mth.floor(playerX);
        int cameraBlockZ = Mth.floor(playerZ);
        
        int cameraChunkX = cameraBlockX >> 4;
        int cameraChunkZ = cameraBlockZ >> 4;
        ChunkPos cameraChunkPos = new ChunkPos(
            cameraChunkX, cameraChunkZ
        );
        
        Preset preset = presets.computeIfAbsent(
            cameraChunkPos.toLong(),
            whatever -> {
                return createPresetByChunkPos(cameraChunkX, cameraChunkZ);
            }
        );
        preset.lastActiveTime = System.nanoTime();
        
        this.chunks = preset.data;
        this.currentPreset = preset;
        
        Minecraft.getInstance().getProfiler().pop();
    }
    
    @Override
    public void setDirty(int cx, int cy, int cz, boolean isImportant) {
        if (IPSableCompat.isSablePresent && SableInterface.isSablePlotChunk(level, ChunkPos.asLong(cx, cz))) {
            super.setDirty(cx, cy, cz, isImportant);
        } else {
            // portal_noCreateDirty: don't create a column just to mark it dirty. RenderSections are
            // created dirty, so a column that doesn't exist yet needs no marking. Creating it here
            // (from light/chunk updates of every loaded chunk) allocated ~96 GL objects per column.
            int clampedCy = Mth.clamp(cy, minSectionY, endSectionY - 1);
            RenderChunk builtChunk = rawGet(cx, clampedCy, cz);
            if (builtChunk != null) {
                builtChunk.setDirty(isImportant);
            }
        }
    }
    
    public RenderChunk provideBuiltChunkByChunkPos(int cx, int cy, int cz) {
        Column column = provideColumn(ChunkPos.asLong(cx, cz));
        int offsetChunkY = Mth.clamp(
            cy - McHelper.getMinSectionY(level), 0, McHelper.getYSectionNumber(level) - 1
        );
        return column.chunks[offsetChunkY];
    }
    
    /**
     * {@link ViewArea#repositionCamera(double, double)}
     */
    private Preset createPresetByChunkPos(int sectionX, int sectionZ) {
        RenderChunk[] sections1 =
            new RenderChunk[this.chunkGridSizeX * this.chunkGridSizeY * this.chunkGridSizeZ];
        
        for (int cx = 0; cx < this.chunkGridSizeX; ++cx) {
            int xBlockSize = this.chunkGridSizeX * 16;
            int xStart = (sectionX << 4) - xBlockSize / 2;
            int px = xStart + Math.floorMod(cx * 16 - xStart, xBlockSize);
            
            for (int cz = 0; cz < this.chunkGridSizeZ; ++cz) {
                int zBlockSize = this.chunkGridSizeZ * 16;
                int zStart = (sectionZ << 4) - zBlockSize / 2;
                int pz = zStart + Math.floorMod(cz * 16 - zStart, zBlockSize);
                
                Validate.isTrue(px % 16 == 0);
                Validate.isTrue(pz % 16 == 0);
                
                Column column = provideColumn(ChunkPos.asLong(px >> 4, pz >> 4));
                
                for (int offsetCy = 0; offsetCy < this.chunkGridSizeY; ++offsetCy) {
                    int index = this.getChunkIndex(cx, offsetCy, cz);
                    sections1[index] = column.chunks[offsetCy];
                }
            }
        }
        
        return new Preset(sections1);
    }
    
    /**
     * {@link ViewArea#repositionCamera(double, double)}
     */
    private void foreachPresetCoveredChunkPoses(
        int centerChunkX, int centerChunkZ,
        LongConsumer func
    ) {
        RenderChunk[] sections1 =
            new RenderChunk[this.chunkGridSizeX * this.chunkGridSizeY * this.chunkGridSizeZ];
        
        for (int cx = 0; cx < this.chunkGridSizeX; ++cx) {
            int xBlockSize = this.chunkGridSizeX * 16;
            int xStart = (centerChunkX << 4) - xBlockSize / 2;
            int px = xStart + Math.floorMod(cx * 16 - xStart, xBlockSize);
            
            for (int cz = 0; cz < this.chunkGridSizeZ; ++cz) {
                int zBlockSize = this.chunkGridSizeZ * 16;
                int zStart = (centerChunkZ << 4) - zBlockSize / 2;
                int pz = zStart + Math.floorMod(cz * 16 - zStart, zBlockSize);
                
                Validate.isTrue(px % 16 == 0);
                Validate.isTrue(pz % 16 == 0);
                
                long sectionPos = ChunkPos.asLong(px >> 4, pz >> 4);
                
                func.accept(sectionPos);
            }
        }
    }
    
    //copy because private
    private int getChunkIndex(int x, int y, int z) {
        return (z * this.chunkGridSizeY + y) * this.chunkGridSizeX + x;
    }
    
    public Column provideColumn(long sectionPos) {
        return columnMap.computeIfAbsent(sectionPos, this::createColumn);
    }
    
    private Column createColumn(long sectionPos) {
        RenderChunk[] array = new RenderChunk[chunkGridSizeY];
        
        int sectionX = ChunkPos.getX(sectionPos);
        int sectionZ = ChunkPos.getZ(sectionPos);
        
        int minY = McHelper.getMinY(level);
        
        for (int offsetCY = 0; offsetCY < chunkGridSizeY; offsetCY++) {
            int originX = sectionX << 4;
            int originY = (offsetCY << 4) + minY;
            int originZ = sectionZ << 4;
            
            RenderChunk builtChunk = sectionPool.pollLast();
            if (builtChunk != null) {
                // cancels tasks, marks uncompiled+dirty, keeps the existing GL buffers
                builtChunk.setOrigin(originX, originY, originZ);
            }
            else {
                builtChunk = factory.new RenderChunk(0, originX, originY, originZ);
            }
            
            array[offsetCY] = builtChunk;
        }
        
        return new Column(array);
    }
    
    private void tick() {
        if (!isAlive) {
            return;
        }
        
        ClientLevel worldClient = Minecraft.getInstance().level;
        if (worldClient != null) {
            if (GcMonitor.isMemoryNotEnough()) {
                if (worldClient.getGameTime() % 3 == 0) {
                    purge();
                }
            }
            else {
                if (worldClient.getGameTime() % 213 == 66) {
                    purge();
                }
            }
        }
    }
    
    private void purge() {
        Minecraft.getInstance().getProfiler().push("my_built_section_storage_purge");
        
        long dropTime = Helper.secondToNano(GcMonitor.isMemoryNotEnough() ? 3 : 20);
        
        long currentTime = System.nanoTime();
        
        presets.long2ObjectEntrySet().removeIf(entry -> {
            Preset preset = entry.getValue();
            
            long centerChunkPos = entry.getLongKey();
            
            boolean shouldDropPreset = shouldDropPreset(dropTime, currentTime, preset);
            
            if (!shouldDropPreset) {
                foreachPresetCoveredChunkPoses(
                    ChunkPos.getX(centerChunkPos),
                    ChunkPos.getZ(centerChunkPos),
                    columnChunkPos -> {
                        Column column = columnMap.get(columnChunkPos);
                        column.mark = currentTime;
                    }
                );
            }
            
            return shouldDropPreset;
        });
        
        long timeThreshold = Helper.secondToNano(5);
        
        ArrayDeque<RenderChunk> toDelete = new ArrayDeque<>();
        
        int maxPoolSize = GcMonitor.isMemoryNotEnough() ? 0 :
            chunkGridSizeX * chunkGridSizeY * 3;
        
        columnMap.long2ObjectEntrySet().removeIf(entry -> {
            Column column = entry.getValue();
            
            boolean shouldRemove = currentTime - column.mark > timeThreshold;
            if (shouldRemove) {
                for (RenderChunk section : column.chunks) {
                    if (sectionPool.size() < maxPoolSize) {
                        ((IERenderSection) section).portal_fullyReset();
                        sectionPool.addLast(section);
                    }
                    else {
                        toDelete.add(section);
                    }
                }
            }
            
            return shouldRemove;
        });
        
        if (!toDelete.isEmpty()) {
            IPGlobal.PRE_GAME_RENDER_TASK_LIST.addTask(() -> {
                if (toDelete.isEmpty()) {
                    return true;
                }
                
                int num = 0;
                while (!toDelete.isEmpty() && num < 100) {
                    RenderChunk builtChunk = toDelete.poll();
                    builtChunk.releaseBuffers();
                    num++;
                }
                
                return false;
            });
        }
        
        Minecraft.getInstance().getProfiler().pop();
    }
    
    private boolean shouldDropPreset(long dropTime, long currentTime, Preset preset) {
        if (preset.data == this.chunks) {
            return false;
        }
        return currentTime - preset.lastActiveTime > dropTime;
    }
    
    private Set<RenderChunk> getAllActiveBuiltChunks() {
        HashSet<RenderChunk> result = new HashSet<>();
        
        presets.forEach((key, preset) -> {
            result.addAll(Arrays.asList(preset.data));
        });
        
        if (chunks != null) {
            result.addAll(Arrays.asList(chunks));
        }
        
        // if this.chunks are all null, it will have a null
        result.remove(null);
        
        return result;
    }
    
    public int getManagedSectionNum() {
        return columnMap.size() * chunkGridSizeY;
    }
    
    public String getDebugString() {
        return String.format(
            "Built Section Storage Columns:%s",
            columnMap.size()
        );
    }
    
    public int getRadius() {
        return (chunkGridSizeX - 1) / 2;
    }
    
    public boolean isRegionActive(int cxStart, int czStart, int cxEnd, int czEnd) {
        for (int cx = cxStart; cx <= cxEnd; cx++) {
            for (int cz = czStart; cz <= czEnd; cz++) {
                if (columnMap.containsKey(ChunkPos.asLong(cx, cz))) {
                    return true;
                }
            }
        }
        
        return false;
    }
    
    public void onChunkUnload(int sectionX, int sectionZ) {
        long sectionPos = ChunkPos.asLong(sectionX, sectionZ);
        Column column = columnMap.get(sectionPos);
        if (column != null) {
            for (RenderChunk builtChunk : column.chunks) {
                ((IERenderSection) builtChunk).portal_fullyReset();
            }
        }
    }
    
    public RenderChunk getSectionFromRawArray(
        BlockPos sectionOrigin, RenderChunk[] chunks
    ) {
        int i = Mth.floorDiv(sectionOrigin.getX(), 16);
        int j = Mth.floorDiv(sectionOrigin.getY() - McHelper.getMinY(level), 16);
        int k = Mth.floorDiv(sectionOrigin.getZ(), 16);
        if (j >= 0 && j < this.chunkGridSizeY) {
            i = Mth.positiveModulo(i, this.chunkGridSizeX);
            k = Mth.positiveModulo(k, this.chunkGridSizeZ);
            return chunks[this.getChunkIndex(i, j, k)];
        }
        else {
            return null;
        }
    }
    
    // NOTE it may be accessed from another thread
    @Nullable
    @Override
    protected RenderChunk getRenderChunkAt(BlockPos pos) {
        int i = Mth.floorDiv(pos.getX(), 16);
        int j = Mth.floorDiv(pos.getY() - McHelper.getMinY(level), 16);
        int k = Mth.floorDiv(pos.getZ(), 16);
        if (j >= 0 && j < this.chunkGridSizeY) {
            i = Mth.positiveModulo(i, this.chunkGridSizeX);
            k = Mth.positiveModulo(k, this.chunkGridSizeZ);
            int sectionIndex = this.getChunkIndex(i, j, k);
            RenderChunk result = this.chunks[sectionIndex];
            
            if (result == null) {
                Helper.err("Null RenderChunk " + pos);
                return null;
            }
            
            ((IERenderSection) result).portal_setIndex(sectionIndex);
            return result;
        }
        else {
            return null;
        }
    }
    
    @Nullable
    public RenderChunk rawFetch(int cx, int cy, int cz, long timeMark) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }
        
        long l = ChunkPos.asLong(cx, cz);
        Column column = provideColumn(l);
        
        column.mark = timeMark;
        
        int yOffset = cy - minSectionY;
        
        return column.chunks[yOffset];
    }
    
    @Nullable
    public RenderChunk rawGet(int cx, int cy, int cz) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }
        
        long l = ChunkPos.asLong(cx, cz);
        Column column = columnMap.get(l);
        
        if (column == null) {
            return null;
        }
        
        int yOffset = cy - minSectionY;
        
        return column.chunks[yOffset];
    }
}
