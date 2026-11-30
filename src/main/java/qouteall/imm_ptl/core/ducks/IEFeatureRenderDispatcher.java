package qouteall.imm_ptl.core.ducks;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;

@Environment(EnvType.CLIENT)
public interface IEFeatureRenderDispatcher {
    MultiBufferSource.BufferSource ip_getBufferSource();
    
    OutlineBufferSource ip_getOutlineBufferSource();
    
    MultiBufferSource.BufferSource ip_getCrumblingBufferSource();
    
    void ip_setBufferSources(
        MultiBufferSource.BufferSource bufferSource,
        OutlineBufferSource outlineBufferSource,
        MultiBufferSource.BufferSource crumblingBufferSource
    );
}
