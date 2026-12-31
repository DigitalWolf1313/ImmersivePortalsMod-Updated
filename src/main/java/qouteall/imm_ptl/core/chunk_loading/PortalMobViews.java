package qouteall.imm_ptl.core.chunk_loading;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Makes mobs treat every portal destination that a player loads as a place where that player is.
 * Vanilla only measures from the player's real position, so it despawns mobs seen through
 * a portal that leads far away, and it never spawns mobs there.
 */
public class PortalMobViews {
    // Vanilla spawns mobs within 8 chunks and 128 blocks of a player.
    private static final int SPAWN_CHUNK_RADIUS = 8;
    private static final double SPAWN_DISTANCE_SQR = 128 * 128;
    
    public record View(ResourceKey<Level> dimension, Vec3 pos, int chunkRadius) {
        private ChunkPos centerChunk() {
            return ChunkPos.containing(BlockPos.containing(pos));
        }
        
        private boolean isCloseEnoughForSpawning(ChunkPos chunk) {
            double dx = chunk.getMiddleBlockX() - pos.x;
            double dz = chunk.getMiddleBlockZ() - pos.z;
            return dx * dx + dz * dz < SPAWN_DISTANCE_SQR;
        }
    }
    
    /**
     * Returns the squared distance to the nearest view in this dimension.
     * Returns the given distance when that is smaller.
     */
    public static double getNearestDistanceSqr(
        ServerLevel level, double x, double y, double z, double distanceSqr
    ) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.isSpectator()) {
                continue;
            }
            
            for (View view : ImmPtlChunkTracking.getPlayerInfo(player).mobViews) {
                if (view.dimension() == level.dimension()) {
                    distanceSqr = Math.min(distanceSqr, view.pos().distanceToSqr(x, y, z));
                }
            }
        }
        
        return distanceSqr;
    }
    
    /**
     * Returns the chunks around the views that can be simulated.
     */
    public static LongOpenHashSet getViewedChunks(ServerLevel level) {
        LongOpenHashSet result = new LongOpenHashSet();
        int simulationDistance = level.getServer().getPlayerList().getSimulationDistance();
        
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.isSpectator()) {
                continue;
            }
            
            for (View view : ImmPtlChunkTracking.getPlayerInfo(player).mobViews) {
                if (view.dimension() != level.dimension()) {
                    continue;
                }
                
                ChunkPos center = view.centerChunk();
                int radius = Math.min(
                    SPAWN_CHUNK_RADIUS, Math.min(view.chunkRadius(), simulationDistance)
                );
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        result.add(ChunkPos.pack(center.x() + dx, center.z() + dz));
                    }
                }
            }
        }
        
        return result;
    }
    
    public static boolean isCloseEnoughForSpawning(ServerPlayer player, ServerLevel level, ChunkPos chunk) {
        if (player.isSpectator()) {
            return false;
        }
        
        for (View view : ImmPtlChunkTracking.getPlayerInfo(player).mobViews) {
            if (view.dimension() == level.dimension() &&
                view.centerChunk().getChessboardDistance(chunk) <= view.chunkRadius() &&
                view.isCloseEnoughForSpawning(chunk)
            ) {
                return true;
            }
        }
        
        return false;
    }
}
