package qouteall.imm_ptl.core.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;

/**
 * A vanilla storage only holds the chunks within a square around the view center.
 * The chunks outside it, such as the ones seen through portals, are held in extra vanilla storages called tiles.
 * Vanilla's methods run on whichever storage covers the chunk, so other mods' hooks keep working.
 */
@Mixin(ClientChunkCache.class)
public abstract class MixinClientChunkCache {
    @Unique
    private static final String ip_STORAGE_FIELD =
        "Lnet/minecraft/client/multiplayer/ClientChunkCache;storage:Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;";
    
    // This is the smallest radius that vanilla gives to a storage.
    @Unique
    private static final int ip_TILE_RADIUS = 5;
    @Unique
    private static final int ip_TILE_WIDTH = ip_TILE_RADIUS * 2 + 1;
    
    @Shadow
    private volatile ClientChunkCache.Storage storage;
    
    @Shadow
    @Final
    private ClientLevel level;
    
    // The map is replaced instead of modified, so other threads can read it without locking.
    @Unique
    private volatile Long2ObjectOpenHashMap<ClientChunkCache.Storage> ip_tiles = new Long2ObjectOpenHashMap<>();
    
    @Shadow
    private static int calculateStorageRange(int viewRange) {
        throw new AssertionError();
    }
    
    @WrapOperation(
        method = {
            "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;",
            "replaceBiomes"
        },
        at = @At(value = "FIELD", target = ip_STORAGE_FIELD, opcode = Opcodes.GETFIELD)
    )
    private ClientChunkCache.Storage ip_routeAccess(
        ClientChunkCache cache, Operation<ClientChunkCache.Storage> original,
        @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z
    ) {
        return ip_findStorage(original.call(cache), x, z);
    }
    
    @WrapOperation(
        method = "drop",
        at = @At(value = "FIELD", target = ip_STORAGE_FIELD, opcode = Opcodes.GETFIELD)
    )
    private ClientChunkCache.Storage ip_routeDrop(
        ClientChunkCache cache, Operation<ClientChunkCache.Storage> original,
        @Local(argsOnly = true) ChunkPos pos
    ) {
        return ip_findStorage(original.call(cache), pos.x(), pos.z());
    }
    
    @WrapOperation(
        method = "onSectionEmptinessChanged",
        at = @At(value = "FIELD", target = ip_STORAGE_FIELD, opcode = Opcodes.GETFIELD)
    )
    private ClientChunkCache.Storage ip_routeSectionChange(
        ClientChunkCache cache, Operation<ClientChunkCache.Storage> original,
        @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 2) int z
    ) {
        return ip_findStorage(original.call(cache), x, z);
    }
    
    @WrapOperation(
        method = "replaceWithPacketData",
        at = @At(value = "FIELD", target = ip_STORAGE_FIELD, opcode = Opcodes.GETFIELD)
    )
    private ClientChunkCache.Storage ip_routeLoad(
        ClientChunkCache cache, Operation<ClientChunkCache.Storage> original,
        @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z
    ) {
        ClientChunkCache.Storage main = original.call(cache);
        return main.inRange(x, z) ? main : ip_getOrCreateTile(x, z);
    }
    
    @Inject(method = "drop", at = @At("TAIL"))
    private void ip_onDropped(ChunkPos pos, CallbackInfo ci) {
        ip_removeTileIfEmpty(ip_tileKey(pos.x(), pos.z()));
    }
    
    @WrapMethod(method = "updateViewCenter")
    private void ip_onViewCenterChanged(int x, int z, Operation<Void> original) {
        boolean moved = x != storage.viewCenterX || z != storage.viewCenterZ;
        original.call(x, z);
        if (moved) {
            ip_moveOutOfWindow(x, z, storage.chunkRadius);
            ip_moveIntoWindow();
        }
    }
    
    @WrapMethod(method = "updateViewRadius")
    private void ip_onViewRadiusChanged(int viewRange, Operation<Void> original) {
        // Vanilla discards the chunks that do not fit the new window, so they are moved out first.
        ip_moveOutOfWindow(storage.viewCenterX, storage.viewCenterZ, calculateStorageRange(viewRange));
        
        original.call(viewRange);
        ip_shareTrackingSetsWithTiles();
        ip_moveIntoWindow();
    }
    
    @WrapOperation(
        method = "onLightUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;setSectionDirty(III)V")
    )
    private void ip_dirtyOwnExtractor(LevelExtractor extractor, int x, int y, int z, Operation<Void> original) {
        original.call(ClientWorldLoader.getWorldExtractor(level.dimension()), x, y, z);
    }
    
    // Vanilla clears the older buffer of each set and reuses it.
    // The outer view and a same-dimension portal view each extract once per frame,
    // and the occlusion graph may apply the sets of an earlier extraction after a later flip.
    // So the buffer is replaced instead.
    @Inject(method = "flipUpdateTrackingSets", at = @At("HEAD"))
    private void ip_replaceNextTrackingSets(CallbackInfo ci) {
        int next = (storage.updatingSetsIndex + 1) % 2;
        storage.addedEmptySections[next] = new LongOpenHashSet();
        storage.removedEmptySections[next] = new LongOpenHashSet();
        storage.addedLoadedChunks[next] = new LongOpenHashSet();
        storage.removedLoadedChunks[next] = new LongOpenHashSet();
    }
    
    @Inject(method = "flipUpdateTrackingSets", at = @At("TAIL"))
    private void ip_onTrackingSetsFlipped(CallbackInfo ci) {
        ip_shareTrackingSetsWithTiles();
    }
    
    @Unique
    private void ip_shareTrackingSetsWithTiles() {
        for (ClientChunkCache.Storage tile : ip_tiles.values()) {
            ip_shareTrackingSets(tile);
        }
    }
    
    // The level renderer only reads the main storage's sets, so the tiles record into them.
    @Unique
    private void ip_shareTrackingSets(ClientChunkCache.Storage tile) {
        ClientChunkCache.Storage main = storage;
        for (int i = 0; i < 2; i++) {
            tile.addedEmptySections[i] = main.addedEmptySections[i];
            tile.removedEmptySections[i] = main.removedEmptySections[i];
            tile.addedLoadedChunks[i] = main.addedLoadedChunks[i];
            tile.removedLoadedChunks[i] = main.removedLoadedChunks[i];
        }
        tile.updatingSetsIndex = main.updatingSetsIndex;
    }
    
    @ModifyReturnValue(method = "getLoadedChunksCount", at = @At("RETURN"))
    private int ip_countTileChunks(int count) {
        for (ClientChunkCache.Storage tile : ip_tiles.values()) {
            count += tile.chunkCount;
        }
        return count;
    }
    
    /**
     * Returns the tile that covers the position.
     * Returns the main storage when it covers the position, or when no tile does.
     */
    @Unique
    private ClientChunkCache.Storage ip_findStorage(ClientChunkCache.Storage main, int x, int z) {
        if (main.inRange(x, z)) {
            return main;
        }
        ClientChunkCache.Storage tile = ip_tiles.get(ip_tileKey(x, z));
        return tile != null ? tile : main;
    }
    
    @Unique
    private static long ip_tileKey(int x, int z) {
        return ChunkPos.pack(Math.floorDiv(x, ip_TILE_WIDTH), Math.floorDiv(z, ip_TILE_WIDTH));
    }
    
    @Unique
    private ClientChunkCache.Storage ip_getOrCreateTile(int x, int z) {
        long key = ip_tileKey(x, z);
        ClientChunkCache.Storage tile = ip_tiles.get(key);
        if (tile == null) {
            tile = ((ClientChunkCache) (Object) this).new Storage(ip_TILE_RADIUS);
            tile.viewCenterX = Math.floorDiv(x, ip_TILE_WIDTH) * ip_TILE_WIDTH + ip_TILE_RADIUS;
            tile.viewCenterZ = Math.floorDiv(z, ip_TILE_WIDTH) * ip_TILE_WIDTH + ip_TILE_RADIUS;
            ip_shareTrackingSets(tile);
            
            Long2ObjectOpenHashMap<ClientChunkCache.Storage> newTiles = new Long2ObjectOpenHashMap<>(ip_tiles);
            newTiles.put(key, tile);
            ip_tiles = newTiles;
        }
        return tile;
    }
    
    @Unique
    private void ip_removeTileIfEmpty(long key) {
        ClientChunkCache.Storage tile = ip_tiles.get(key);
        if (tile != null && tile.chunkCount == 0) {
            Long2ObjectOpenHashMap<ClientChunkCache.Storage> newTiles = new Long2ObjectOpenHashMap<>(ip_tiles);
            newTiles.remove(key);
            ip_tiles = newTiles;
        }
    }
    
    @Unique
    private void ip_moveOutOfWindow(int centerX, int centerZ, int radius) {
        ClientChunkCache.Storage main = storage;
        for (int i = 0; i < main.chunks.length(); i++) {
            LevelChunk chunk = main.chunks.get(i);
            if (chunk != null) {
                ChunkPos pos = chunk.getPos();
                if (Math.abs(pos.x() - centerX) > radius || Math.abs(pos.z() - centerZ) > radius) {
                    ip_move(chunk, main, ip_getOrCreateTile(pos.x(), pos.z()));
                }
            }
        }
    }
    
    @Unique
    private void ip_moveIntoWindow() {
        ClientChunkCache.Storage main = storage;
        // The iterated map is not affected by tiles being removed, because removal replaces the map.
        for (Long2ObjectOpenHashMap.Entry<ClientChunkCache.Storage> entry : ip_tiles.long2ObjectEntrySet()) {
            ClientChunkCache.Storage tile = entry.getValue();
            for (int i = 0; i < tile.chunks.length(); i++) {
                LevelChunk chunk = tile.chunks.get(i);
                if (chunk != null && main.inRange(chunk.getPos().x(), chunk.getPos().z())) {
                    ip_move(chunk, tile, main);
                }
            }
            ip_removeTileIfEmpty(entry.getLongKey());
        }
    }
    
    /**
     * Moves a loaded chunk between storages without unloading it.
     */
    @Unique
    private static void ip_move(LevelChunk chunk, ClientChunkCache.Storage from, ClientChunkCache.Storage to) {
        ChunkPos pos = chunk.getPos();
        to.chunks.set(to.getIndex(pos.x(), pos.z()), chunk);
        to.chunkCount++;
        from.chunks.set(from.getIndex(pos.x(), pos.z()), null);
        from.chunkCount--;
    }
}
