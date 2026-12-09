package qouteall.imm_ptl.core.mixin.client.render.framebuffer;

import qouteall.imm_ptl.core.render.IPGlHelper;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.StencilTargetHelper;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.DirectStateAccess$Emulated")
public class MixinDirectStateAccess_Emulated {
    // Vanilla reuses one framebuffer for clears and copies,
    // so the stencil attachment must be detached when the depth texture has no stencil.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int[] colorTextures, int[] colorMipLevels, int depthTexture, int level,
        int stencilTexture, int stencilLevel, int target, CallbackInfo ci
    ) {
        int bindTarget = target == 0 ? GL30.GL_DRAW_FRAMEBUFFER : target;
        int oldFrameBuffer = IPGlHelper.gsm().getFrameBuffer(bindTarget);
        
        IPGlHelper.gsm()._glBindFramebuffer(bindTarget, frameBuffer);
        
        if (StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            GL30.glFramebufferTexture2D(
                bindTarget, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_TEXTURE_2D, depthTexture, level
            );
        }
        else {
            GL30.glFramebufferTexture2D(
                bindTarget, GL30.GL_STENCIL_ATTACHMENT, GL30.GL_TEXTURE_2D, 0, level
            );
        }
        
        if (target == 0) {
            IPGlHelper.gsm()._glBindFramebuffer(bindTarget, oldFrameBuffer);
        }
    }
}