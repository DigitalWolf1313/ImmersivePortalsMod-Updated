package qouteall.imm_ptl.core.mixin.common.mob_spawning;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.PortalMobViews;

@Mixin(Mob.class)
public class MixinMob_PortalDespawn {
    @ModifyExpressionValue(
        method = "checkDespawn",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"
        )
    )
    private double ip_considerPortalViews(double original) {
        Mob this_ = (Mob) (Object) this;
        if (this_.level() instanceof ServerLevel level) {
            return PortalMobViews.getNearestDistanceSqr(
                level, this_.getX(), this_.getY(), this_.getZ(), original
            );
        }
        return original;
    }
}
