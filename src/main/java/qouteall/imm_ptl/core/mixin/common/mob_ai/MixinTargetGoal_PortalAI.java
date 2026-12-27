package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(TargetGoal.class)
public class MixinTargetGoal_PortalAI {
    @Shadow
    @Final
    protected Mob mob;
    
    @Shadow
    protected LivingEntity targetMob;
    
    @Shadow
    private int unseenTicks;
    
    @Inject(method = "canContinueToUse()Z", at = @At("HEAD"), cancellable = true)
    private void ip_keepPortalTarget(CallbackInfoReturnable<Boolean> cir) {
        if (!IPGlobal.enableCrossPortalMobAI) {
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null) {
            target = targetMob;
        }
        if (target == null) {
            return;
        }
        if (CrossPortalMobAI.isPursuing(mob, target)) {
            // The mob keeps the target while it walks to the portal without seeing it.
            unseenTicks = 0;
        }
        else if (target.level() != mob.level()) {
            cir.setReturnValue(false);
        }
    }
}
