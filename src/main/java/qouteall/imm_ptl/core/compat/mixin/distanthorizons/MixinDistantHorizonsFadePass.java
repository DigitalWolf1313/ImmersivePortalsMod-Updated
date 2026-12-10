package qouteall.imm_ptl.core.compat.mixin.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.wrapperInterfaces.modAccessor.IImmersivePortalsAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;

/**
 * Distant Horizons skips the vanilla fade while a portal renders.
 * The fade is allowed when the portal stencil can keep it inside the portal view.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
public abstract class MixinDistantHorizonsFadePass {
    @WrapOperation(
        method = "renderFadePass",
        at = @At(
            value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/modAccessor/IImmersivePortalsAccessor;isRenderingPortal()Z"
        ),
        remap = false,
        require = 0
    )
    private boolean ip$fadeInPortalView(IImmersivePortalsAccessor accessor, Operation<Boolean> original) {
        return original.call(accessor) && !IPDistantHorizonsCompat.canFadeInPortalView();
    }
}
