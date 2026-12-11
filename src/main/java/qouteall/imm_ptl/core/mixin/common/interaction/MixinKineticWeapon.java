package qouteall.imm_ptl.core.mixin.common.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.block_manipulation.SpearThroughPortal;

@Mixin(KineticWeapon.class)
public class MixinKineticWeapon {
    @WrapOperation(
        method = "damageEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/item/component/KineticWeapon;getMotion(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 ip$rotateTargetMotion(Entity entity, Operation<Vec3> original) {
        return SpearThroughPortal.toAttackerFrame(entity, original.call(entity));
    }
}
