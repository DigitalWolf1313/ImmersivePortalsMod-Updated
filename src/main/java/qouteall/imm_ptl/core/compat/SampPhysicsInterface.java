package qouteall.imm_ptl.core.compat;

import dev.samp.sampphysics.api.Pods;
import dev.samp.sampphysics.grid.ClientPodGrid;
import dev.samp.sampphysics.grid.PodGrid;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

public class SampPhysicsInterface {
    public static Invoker invoker = new Invoker();
    
    public static class Invoker {
        public boolean isPodChunk(Level level, ChunkPos pos) {
            return false;
        }
        
        public void onRemoteWorldTicked(Level level) {
        
        }
    }
    
    public static class OnSampPhysicsPresent extends Invoker {
        @Override
        public boolean isPodChunk(Level level, ChunkPos pos) {
            return Pods.isZoneSpace(level, pos.getWorldPosition());
        }
        
        @Override
        public void onRemoteWorldTicked(Level level) {
            if (PodGrid.forLevel(level) instanceof ClientPodGrid grid) {
                grid.endOfTick();
            }
        }
    }
}
