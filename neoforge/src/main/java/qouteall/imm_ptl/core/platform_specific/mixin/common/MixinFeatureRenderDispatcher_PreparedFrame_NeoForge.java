package qouteall.imm_ptl.core.platform_specific.mixin.common;

import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/**
 * NeoForge adds this check to the always-on-top condition of the main pass.
 * Vanilla only checks the gizmos, which {@code MixinLevelRenderer} already hides in portal views.
 */
@Mixin(FeatureRenderDispatcher.PreparedFrame.class)
public class MixinFeatureRenderDispatcher_PreparedFrame_NeoForge {
    // The always-on-top pass clears the depth of the main render target, which a portal view shares with the outer view.
    // The cleared depth would make the translucents of the outer view draw over everything.
    @Inject(method = "hasAnyAlwaysOnTop", at = @At("HEAD"), cancellable = true)
    private void ip_noAlwaysOnTopInPortalView(CallbackInfoReturnable<Boolean> cir) {
        if (WorldRenderInfo.isRendering()) {
            cir.setReturnValue(false);
        }
    }
}
