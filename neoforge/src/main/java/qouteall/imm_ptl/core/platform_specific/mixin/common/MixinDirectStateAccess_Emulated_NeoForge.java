package qouteall.imm_ptl.core.platform_specific.mixin.common;

import com.mojang.blaze3d.opengl.GlStateManager;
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
@Mixin(targets = "com.mojang.blaze3d.opengl.DirectStateAccess$Emulated")
public class MixinDirectStateAccess_Emulated_NeoForge {
    // NeoForge detaches the stencil attachment when useStencil is false.
    // A depth texture with a stencil component must then be attached to the combined slot.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int colorTexture, int depthTexture, int level, int target, boolean useStencil,
        CallbackInfo ci
    ) {
        if (useStencil || !StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            return;
        }
        
        int bindTarget = target == 0 ? GL30.GL_DRAW_FRAMEBUFFER : target;
        int oldFrameBuffer = GlStateManager.getFrameBuffer(bindTarget);
        
        GlStateManager._glBindFramebuffer(bindTarget, frameBuffer);
        GlStateManager._glFramebufferTexture2D(
            bindTarget, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_TEXTURE_2D, depthTexture, level
        );
        
        if (target == 0) {
            GlStateManager._glBindFramebuffer(bindTarget, oldFrameBuffer);
        }
    }
}
