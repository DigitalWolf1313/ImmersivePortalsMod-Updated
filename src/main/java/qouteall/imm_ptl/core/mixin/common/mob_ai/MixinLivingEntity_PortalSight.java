package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(LivingEntity.class)
public class MixinLivingEntity_PortalSight {
    @Inject(
        method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void ip_sightThroughPortal(
        Entity target, CallbackInfoReturnable<Boolean> cir
    ) {
        if ((Object) this instanceof Mob mob) {
            Boolean result = CrossPortalMobAI.sightOverride(mob, target);
            if (result != null) {
                cir.setReturnValue(result);
            }
        }
    }
}
