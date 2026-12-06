package qouteall.imm_ptl.core.ducks;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.state.level.LevelRenderState;

@Environment(EnvType.CLIENT)
public interface IELevelExtractor {
    LevelRenderState ip_getLevelRenderState();
    
    void ip_setLevelRenderState(LevelRenderState state);
    
    /**
     * Drops the dirty states of the sections of an unloaded chunk column.
     */
    void ip_onChunkUnloaded(int chunkX, int chunkZ);
}
