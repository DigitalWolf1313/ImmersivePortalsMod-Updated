package qouteall.imm_ptl.core.platform_specific.mixin.common;

import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.StencilTargetHelper;

/**
 * The NeoForge build of the method takes an extra {@code useStencil} parameter.
 * The common version of this mixin targets the signature without it.
 */
@Mixin(targets = "com.mojang.blaze3d.opengl.DirectStateAccess$Core")
public class MixinDirectStateAccess_Core_NeoForge {
    // NeoForge detaches the stencil attachment when useStencil is false.
    // A depth texture with a stencil component must then be attached to the combined slot.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int colorTexture, int depthTexture, int level, int target, boolean useStencil,
        CallbackInfo ci
    ) {
        if (!useStencil && StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            ARBDirectStateAccess.glNamedFramebufferTexture(
                frameBuffer, GL30.GL_DEPTH_STENCIL_ATTACHMENT, depthTexture, level
            );
        }
    }
}
