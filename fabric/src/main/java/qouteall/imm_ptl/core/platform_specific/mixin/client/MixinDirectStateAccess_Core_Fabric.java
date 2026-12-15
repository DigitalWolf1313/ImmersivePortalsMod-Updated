package qouteall.imm_ptl.core.platform_specific.mixin.client;

import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.StencilTargetHelper;

/**
 * The NeoForge build of the framebuffer attach method takes a separate stencil texture,
 * so NeoForge has its own variant of this mixin.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.DirectStateAccess$Core")
public class MixinDirectStateAccess_Core_Fabric {
    // Vanilla only attaches the depth texture to the depth slot.
    // A depth texture with a stencil component must also be attached to the combined slot.
    @Inject(method = "bindFrameBufferTextures", at = @At("TAIL"))
    private void ip_attachStencil(
        int frameBuffer, int[] colorTextures, int[] colorMipLevels,
        int depthTexture, int depthMipLevel, int bindSlot,
        CallbackInfo ci
    ) {
        if (StencilTargetHelper.isDepthStencilTexture(depthTexture)) {
            ARBDirectStateAccess.glNamedFramebufferTexture(
                frameBuffer, GL30.GL_DEPTH_STENCIL_ATTACHMENT, depthTexture, depthMipLevel
            );
        }
    }
}
