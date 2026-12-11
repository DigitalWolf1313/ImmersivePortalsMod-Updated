package qouteall.imm_ptl.core.mixin.common.interaction;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.util.Either;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.block_manipulation.SpearThroughPortal;

import java.util.Collection;
import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public class MixinProjectileUtil_Spear {
    @ModifyReturnValue(
        method = "getHitEntitiesAlong(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/component/AttackRange;Ljava/util/function/Predicate;Lnet/minecraft/world/level/ClipContext$Block;)Lcom/mojang/datafixers/util/Either;",
        at = @At("RETURN")
    )
    private static Either<BlockHitResult, Collection<EntityHitResult>> ip$traceThroughPortals(
        Either<BlockHitResult, Collection<EntityHitResult>> result,
        Entity attacker, AttackRange range, Predicate<Entity> matching, ClipContext.Block clipType
    ) {
        // Crosshair picking uses OUTLINE and already handles portals on the client.
        if (attacker instanceof ServerPlayer player && clipType == ClipContext.Block.COLLIDER) {
            return SpearThroughPortal.trace(player, range, matching, clipType, result);
        }
        return result;
    }
}
