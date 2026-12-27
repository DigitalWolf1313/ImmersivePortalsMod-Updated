package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(EnderMan.class)
public class MixinEnderMan_PortalAI {
    // The projected position is not a real place to teleport to.
    @Inject(method = "teleportTowards(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void ip_dontTeleportToProjection(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (CrossPortalMobAI.isAcrossPortal((EnderMan) (Object) this, entity)) {
            cir.setReturnValue(false);
        }
    }
}
