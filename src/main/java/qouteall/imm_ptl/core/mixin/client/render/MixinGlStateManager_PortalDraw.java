package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.PortalDraw;

@Mixin(GlStateManager.class)
public class MixinGlStateManager_PortalDraw {
    // Skips the framebuffer unbind at the end of a portal draw pass, see PortalDraw.
    @Inject(method = "_glBindFramebuffer", at = @At("HEAD"), cancellable = true)
    private static void ip_skipPortalDrawUnbind(int target, int framebuffer, CallbackInfo ci) {
        if (PortalDraw.suppressUnbind && target == GL30.GL_FRAMEBUFFER && framebuffer == 0) {
            PortalDraw.suppressUnbind = false;
            ci.cancel();
        }
    }
}
