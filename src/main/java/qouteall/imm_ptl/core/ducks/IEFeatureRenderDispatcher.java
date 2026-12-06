package qouteall.imm_ptl.core.ducks;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

@Environment(EnvType.CLIENT)
public interface IEFeatureRenderDispatcher {
    StagedVertexBuffer ip_getStagedVertexBuffer();
    
    void ip_setStagedVertexBuffer(StagedVertexBuffer stagedVertexBuffer);
    
    /**
     * Creates a dispatcher that has the same resources but its own frame and feature renderer state.
     */
    FeatureRenderDispatcher ip_createSibling(RenderBuffers renderBuffers);
}
