package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEMob_PortalAI;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;
import qouteall.imm_ptl.core.mob_ai.MobPortalState;

@Mixin(Mob.class)
public abstract class MixinMob_PortalAI implements IEMob_PortalAI {
    @Unique
    private MobPortalState ip_portalState;
    
    @Override
    public @Nullable MobPortalState ip_getPortalState() {
        return ip_portalState;
    }
    
    @Override
    public void ip_setPortalState(MobPortalState state) {
        ip_portalState = state;
    }
    
    @WrapMethod(method = "serverAiStep()V")
    private void ip_runAiWithPortals(Operation<Void> original) {
        CrossPortalMobAI.runAiStep((Mob) (Object) this, original);
    }
    
    @Inject(method = "setTarget(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("TAIL"))
    private void ip_onTargetSet(LivingEntity target, CallbackInfo ci) {
        CrossPortalMobAI.onTargetSet((Mob) (Object) this);
    }
    
    @Inject(
        method = "serverAiStep()V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V")
    )
    private void ip_pushThroughPortal(CallbackInfo ci) {
        CrossPortalMobAI.pushThroughPortal((Mob) (Object) this);
    }
}
