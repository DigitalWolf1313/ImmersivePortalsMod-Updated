package qouteall.imm_ptl.core.compat;

import dev.samp.sampphysics.api.Pods;
import dev.samp.sampphysics.grid.ClientPodGrid;
import dev.samp.sampphysics.grid.PodGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;

public class SampPhysicsInterface {
    public static Invoker invoker = new Invoker();
    
    public static class Invoker {
        public boolean isPodChunk(Level level, int chunkX, int chunkZ) {
            return false;
        }
        
        public void onRemoteWorldTicked(Level level) {
        
        }
    }
    
    public static class OnSampPhysicsPresent extends Invoker {
        @Override
        public boolean isPodChunk(Level level, int chunkX, int chunkZ) {
            return Pods.isZoneSpace(level, new BlockPos(
                SectionPos.sectionToBlockCoord(chunkX), 0, SectionPos.sectionToBlockCoord(chunkZ)
            ));
        }
        
        @Override
        public void onRemoteWorldTicked(Level level) {
            if (PodGrid.forLevel(level) instanceof ClientPodGrid grid) {
                grid.endOfTick();
            }
        }
    }
}
