package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(RangedBowAttackGoal.class)
public class MixinRangedBowAttackGoal_PortalAI {
    // NeoForge widens the goal's mob type from Monster to Mob,
    // so a shadowed field cannot match both loaders.
    @Unique
    private Mob ip_mob;
        
    @Shadow
    private int seeTime;
    
    @Inject(method = "<init>*", at = @At("RETURN"))
    private void ip_captureMob(
        @Coerce Mob mob, double speedModifier, int attackInterval, float attackRadius, CallbackInfo ci
    ) {
        ip_mob = mob;
    }
    
    // The goal runs at a target for a second after regaining sight of it.
    // A target that comes through a portal is already being fought, so the mob holds its ground.
    @Inject(method = "tick()V", at = @At("HEAD"))
    private void ip_dontChargeArrivedTarget(CallbackInfo ci) {
        LivingEntity target = ip_mob.getTarget();
        if (target != null && CrossPortalMobAI.targetJustArrived(ip_mob) &&
            ip_mob.getSensing().hasLineOfSight(target)
        ) {
            seeTime = Math.max(seeTime, 20);
        }
    }
}
