package qouteall.imm_ptl.core.compat.mixin.iris;

import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisPortalShadowCaster;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;

@Mixin(value = ShadowRenderer.class, remap = false)
public class MixinIrisShadowRenderer {
    // Inject before the depth copy so both shadow depth textures include portal surfaces.
    @Inject(
        method = "renderShadows",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;copyPreTranslucentDepth(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;)V"
        )
    )
    private void ip_renderPortalShadows(
        LevelRendererAccessor levelRenderer, Camera playerCamera, CameraRenderState renderState, CallbackInfo ci
    ) {
        IrisPortalShadowCaster.render();
        // Iris has already switched the level renderer to its shadow buffers here.
        CrossPortalEntityRenderer.renderProjectionsInIrisShadowPass(
            ShadowRenderer.MODELVIEW, ShadowRenderer.FRUSTUM,
            levelRenderer.getRenderBuffers().bufferSource()
        );
    }
}
