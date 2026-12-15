package qouteall.imm_ptl.core.platform_specific.mixin.common;

import org.lwjgl.opengl.ARBDirectStateAccess;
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
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.DirectStateAccess$Core")
public class MixinDirectStateAccess_Core_NeoForge {
    // Vanilla attaches the separate stencil texture, which is 0 when the caller passes none.
    // A depth texture with a stencil component must then be attached to the combined slot.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int[] colorTextures, int[] colorMipLevels,
        int depthTexture, int depthMipLevel, int stencilTexture, int stencilMipLevel, int bindSlot,
        CallbackInfo ci
    ) {
        if (stencilTexture == 0 && StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            ARBDirectStateAccess.glNamedFramebufferTexture(
                frameBuffer, GL30.GL_DEPTH_STENCIL_ATTACHMENT, depthTexture, depthMipLevel
            );
        }
    }
}
