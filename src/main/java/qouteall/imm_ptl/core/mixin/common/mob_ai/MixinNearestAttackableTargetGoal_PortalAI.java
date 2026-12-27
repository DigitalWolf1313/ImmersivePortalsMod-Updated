package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(NearestAttackableTargetGoal.class)
public abstract class MixinNearestAttackableTargetGoal_PortalAI extends TargetGoal {
    @Shadow
    @Final
    protected Class<? extends LivingEntity> targetType;
    
    @Shadow
    protected LivingEntity target;
    
    @Shadow
    private TargetingConditions getTargetConditions() {
        throw new AssertionError();
    }
    
    private MixinNearestAttackableTargetGoal_PortalAI() {
        super(null, false);
    }
    
    @Inject(method = "findTarget()V", at = @At("TAIL"))
    private void ip_findTargetThroughPortals(CallbackInfo ci) {
        target = CrossPortalMobAI.findTarget(
            mob, targetType, getTargetConditions(), getFollowDistance(), target
        );
    }
}
