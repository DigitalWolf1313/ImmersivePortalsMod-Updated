package qouteall.imm_ptl.core.compat.voxy_compatibility;

import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import qouteall.q_misc_util.Helper;

/**
 * Registers Voxy's depth samplers with Iris.
 * The Iris sampler API takes GpuTextureView suppliers, while Voxy exposes its depth textures as raw OpenGL ids.
 * The samplers therefore cannot be registered until Voxy moves to the new Iris API.
 */
public final class IPVoxyIrisSamplers {
    private static boolean warned;
    
    private IPVoxyIrisSamplers() {
    }
    
    public static void addSamplers(IrisRenderingPipeline pipeline, SamplerHolder samplers) {
        if (!warned && IPVoxyPipelineBridge.hasPatchData(pipeline)) {
            warned = true;
            Helper.LOGGER.warn("[iPortal] Voxy depth samplers are not registered because Voxy uses the old Iris sampler API");
        }
    }
}
