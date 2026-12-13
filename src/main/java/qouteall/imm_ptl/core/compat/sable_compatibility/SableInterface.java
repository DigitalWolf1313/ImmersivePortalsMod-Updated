package qouteall.imm_ptl.core.compat.sable_compatibility;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Sable does not exist on 1.20.1, so every query reports that no Sable sublevel is involved.
 * The signatures are kept so that call sites shared with the newer branches stay identical.
 */
public class SableInterface {
    
    @Nullable
    public static List<ServerPlayer> getPlayersTrackingPlotChunk(Level level, ChunkPos chunkPos) {
        return null;
    }
    
    public static boolean isSablePlotChunk(Level level, ChunkPos chunkPos) {
        return false;
    }
    
    public static boolean isSablePlotChunk(Level level, long chunkPosLong) {
        return false;
    }
    
    public static boolean isEntityInteractingWithSableSubLevel(Entity entity) {
        return false;
    }
}
