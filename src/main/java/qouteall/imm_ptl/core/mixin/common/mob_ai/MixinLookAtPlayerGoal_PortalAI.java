package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;
import qouteall.imm_ptl.core.portal.Portal;

/** Lets mobs watch players through portals without targeting them. */
@Mixin(LookAtPlayerGoal.class)
public class MixinLookAtPlayerGoal_PortalAI {
    @Shadow
    @Final
    protected Mob mob;
    
    @Shadow
    protected Entity lookAt;
    
    @Shadow
    @Final
    protected float lookDistance;
    
    @Shadow
    @Final
    private boolean onlyHorizontal;
    
    @Shadow
    @Final
    protected Class<? extends LivingEntity> lookAtType;
    
    @Shadow
    @Final
    protected TargetingConditions lookAtContext;
    
    /** The portal that the looked at player is seen through. */
    @Unique
    private @Nullable Portal ip_portal;
    
    // TAIL is only the return after the search, so the random chance of the goal still applies.
    @Inject(method = "canUse()Z", at = @At("TAIL"), cancellable = true)
    private void ip_findPlayerThroughPortal(CallbackInfoReturnable<Boolean> cir) {
        ip_portal = null;
        if (lookAtType != Player.class) {
            return;
        }
        CrossPortalMobAI.Sighting sighting = CrossPortalMobAI.findSighting(
            mob, Player.class, lookAtContext, lookDistance, lookAt
        );
        if (sighting != null) {
            lookAt = sighting.entity();
            ip_portal = sighting.portal();
            cir.setReturnValue(true);
        }
    }
    
    @WrapOperation(
        method = "canContinueToUse()Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"
        )
    )
    private double ip_distanceThroughPortal(Mob self, Entity target, Operation<Double> original) {
        // A combat target is already projected to where it appears.
        if (lookAtType != Player.class || CrossPortalMobAI.isAcrossPortal(self, target)) {
            return original.call(self, target);
        }
        // The player may have arrived on this side, so this goes before the view through the portal.
        // Sight is checked, so walls still hide a player that is seen through a portal.
        if (target.level() == self.level()) {
            double direct = original.call(self, target);
            if (direct <= lookDistance * lookDistance &&
                (ip_portal == null || self.hasLineOfSight(target))
            ) {
                ip_portal = null;
                return direct;
            }
        }
        
        if (ip_portal != null && CrossPortalMobAI.appearsInPortal(self, ip_portal, target)) {
            return self.distanceToSqr(ip_portal.inverseTransformPoint(target.position()));
        }
        
        // The player may have left through a portal.
        CrossPortalMobAI.Sighting sighting = CrossPortalMobAI.findSighting(
            self, Player.class, lookAtContext, lookDistance, null
        );
        if (sighting != null && sighting.entity() == target) {
            ip_portal = sighting.portal();
            return sighting.distance() * sighting.distance();
        }
        return Double.MAX_VALUE;
    }
    
    @WrapOperation(
        method = "tick()V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/control/LookControl;setLookAt(DDD)V")
    )
    private void ip_lookAtPortal(LookControl control, double x, double y, double z, Operation<Void> original) {
        if (ip_portal == null || CrossPortalMobAI.isAcrossPortal(mob, lookAt)) {
            original.call(control, x, y, z);
            return;
        }
        Vec3 apparent = ip_portal.inverseTransformPoint(lookAt.getEyePosition());
        original.call(control, apparent.x, onlyHorizontal ? y : apparent.y, apparent.z);
    }
}
