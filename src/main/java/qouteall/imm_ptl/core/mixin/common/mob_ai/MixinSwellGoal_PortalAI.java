package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.ai.goal.SwellGoal;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

// An explosion does not reach through a portal, so the creeper walks through before swelling.
@Mixin(SwellGoal.class)
public class MixinSwellGoal_PortalAI {
    @Shadow
    @Final
    private Creeper creeper;
    
    @Inject(method = "canUse()Z", at = @At("HEAD"), cancellable = true)
    private void ip_dontStartThroughPortal(CallbackInfoReturnable<Boolean> cir) {
        if (creeper.getSwellDir() <= 0 && CrossPortalMobAI.isAcrossPortal(creeper, creeper.getTarget())) {
            cir.setReturnValue(false);
        }
    }
    
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void ip_dontSwellThroughPortal(CallbackInfo ci) {
        if (CrossPortalMobAI.isAcrossPortal(creeper, creeper.getTarget())) {
            creeper.setSwellDir(-1);
            ci.cancel();
        }
    }
}
