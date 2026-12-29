package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(MeleeAttackGoal.class)
public class MixinMeleeAttackGoal_PortalAI {
    @Shadow
    @Final
    protected PathfinderMob mob;
    
    // The path to a portal ends in front of it, and a short path can end right after arriving.
    // Stopping the goal there would lower the arms of the mob until the goal starts again.
    @Inject(method = "canContinueToUse()Z", at = @At("HEAD"), cancellable = true)
    private void ip_keepAttackingThroughPortal(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity target = mob.getTarget();
        if (target != null && target.isAlive() &&
            (CrossPortalMobAI.isAcrossPortal(mob, target) || CrossPortalMobAI.arrivedAggressive(mob))
        ) {
            cir.setReturnValue(true);
        }
    }
}
