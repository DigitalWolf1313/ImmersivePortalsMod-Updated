package qouteall.imm_ptl.peripheral.mixin.client.alternate_dimension;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.peripheral.alternate_dimension.AlternateDimensions;

@Mixin(SkyRenderer.class)
public class MixinClientLevelData_CVB {
    // Alternate dimensions never darken the sky below the minimum build height.
    @Inject(
        method = "isBelowMinY",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onIsBelowMinY(float deltaPartialTick, ClientLevel level, CallbackInfoReturnable<Boolean> cir) {
        if (AlternateDimensions.isAlternateDimension(level)) {
            cir.setReturnValue(false);
        }
    }
}
