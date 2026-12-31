package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;
import qouteall.imm_ptl.core.mob_ai.PortalAvoidance;

import java.util.Set;

@Mixin(PathNavigation.class)
public class MixinPathNavigation_PortalAI {
    @Shadow
    @Final
    protected Mob mob;
    
    @ModifyVariable(
        method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;",
        at = @At("HEAD"),
        argsOnly = true
    )
    private Set<BlockPos> ip_pathToPortal(Set<BlockPos> targets) {
        return CrossPortalMobAI.redirectPathTargets(mob, targets);
    }
    
    // Cutting a corner must not lead into a portal that the path goes around.
    @WrapOperation(
        method = "shouldTargetNextNodeInDirection",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;canMoveDirectly(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z"
        )
    )
    private boolean ip_noShortcutThroughPortal(
        PathNavigation navigation, Vec3 from, Vec3 to, Operation<Boolean> original
    ) {
        if (!original.call(navigation, from, to)) {
            return false;
        }
        PortalAvoidance avoidance = PortalAvoidance.create(mob, 8);
        // The positions are at the middle of the body for flying and swimming mobs.
        Vec3 toFeet = new Vec3(0, mob.getY() - from.y, 0);
        return avoidance == null || !avoidance.enters(from.add(toFeet), to.add(toFeet));
    }
}
