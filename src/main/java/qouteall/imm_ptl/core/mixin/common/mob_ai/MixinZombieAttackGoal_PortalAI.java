package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(ZombieAttackGoal.class)
public class MixinZombieAttackGoal_PortalAI {
    @Shadow
    @Final
    private Zombie zombie;
    
    @Shadow
    private int raiseArmTicks;
    
    // A new goal lowers the arms for its first ticks.
    @Inject(method = "start()V", at = @At("TAIL"))
    private void ip_keepArmsRaised(CallbackInfo ci) {
        if (CrossPortalMobAI.arrivedAggressive(zombie)) {
            raiseArmTicks = 5;
        }
    }
}
