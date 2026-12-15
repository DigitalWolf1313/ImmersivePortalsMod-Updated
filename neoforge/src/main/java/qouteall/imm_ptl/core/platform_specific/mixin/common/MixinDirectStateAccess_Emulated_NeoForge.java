package qouteall.imm_ptl.core.platform_specific.mixin.common;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.StencilTargetHelper;

/**
 * The NeoForge 26.3 build of the method takes a separate stencil texture.
 * The common version of this mixin targets the signature without it.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.DirectStateAccess$Emulated")
public class MixinDirectStateAccess_Emulated_NeoForge {
    // Vanilla attaches the separate stencil texture, which is 0 when the caller passes none.
    // A depth texture with a stencil component must then be attached to the combined slot.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int[] colorTextures, int[] colorMipLevels,
        int depthTexture, int depthMipLevel, int stencilTexture, int stencilMipLevel, int bindSlot,
        CallbackInfo ci
    ) {
        if (stencilTexture != 0 || !StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            return;
        }

        int bindTarget = bindSlot == 0 ? GL30.GL_DRAW_FRAMEBUFFER : bindSlot;
        int oldFrameBuffer = GlStateManager.getFrameBuffer(bindTarget);

        GlStateManager._glBindFramebuffer(bindTarget, frameBuffer);
        GlStateManager._glFramebufferTexture2D(
            bindTarget, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_TEXTURE_2D, depthTexture, depthMipLevel
        );

        if (bindSlot == 0) {
            GlStateManager._glBindFramebuffer(bindTarget, oldFrameBuffer);
        }
    }
}
