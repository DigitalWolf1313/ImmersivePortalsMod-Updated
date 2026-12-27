package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(Sensing.class)
public class MixinSensing_PortalAI {
    @Shadow
    @Final
    private Mob mob;
    
    // This goes before the per-tick cache, which may hold the result of a check without the portal.
    @Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void ip_sightThroughPortal(Entity target, CallbackInfoReturnable<Boolean> cir) {
        Boolean result = CrossPortalMobAI.sightOverride(mob, target);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }
}
