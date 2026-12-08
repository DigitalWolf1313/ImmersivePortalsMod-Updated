package qouteall.imm_ptl.core.compat.iris_compatibility;

import net.irisshaders.iris.targets.RenderFramebuffer;
import net.irisshaders.iris.shadows.ShadowRenderTargets;

public interface IEIrisNewWorldRenderingPipeline {
    void ip_setIsRenderingWorld(boolean cond);
    
    ShadowRenderTargets ip_getShadowRenderTargets();
    
    void ip_refreshFrameState();

    void ip_refreshTemporalUniforms();

    RenderFramebuffer ip_getPortalFogFramebuffer();
}
