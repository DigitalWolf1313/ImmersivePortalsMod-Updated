package qouteall.imm_ptl.core.compat.mixin.parkourreborn;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.IPParkourRebornCompat;

@Pseudo
@Mixin(targets = "play.parkourreborn.core.client.gear.GrapplerClient", remap = false)
public abstract class MixinParkourRebornGrapplerClient {
    // The vanilla ray of the grappler stops at the portal surface and ignores what is behind the portal.
    // A target found through a portal replaces the result.
    @Inject(method = "find", at = @At("RETURN"), cancellable = true)
    private static void ip$findTargetThroughPortals(
        Minecraft minecraft, LocalPlayer player, CallbackInfoReturnable<Object> cir
    ) {
        Object target = IPParkourRebornCompat.findTargetThroughPortals(minecraft, player);
        if (target != null) {
            cir.setReturnValue(target);
        }
    }
}
