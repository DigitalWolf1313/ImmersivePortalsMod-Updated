package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.PortalAvoidance;

import java.util.Set;

@Mixin(PathFinder.class)
public class MixinPathFinder_PortalAI {
    @Unique
    private PortalAvoidance ip_avoidance;
    
    @Inject(
        method = "findPath(Lnet/minecraft/world/level/PathNavigationRegion;Lnet/minecraft/world/entity/Mob;Ljava/util/Set;FIF)Lnet/minecraft/world/level/pathfinder/Path;",
        at = @At("HEAD")
    )
    private void ip_findPortalsToAvoid(
        PathNavigationRegion region, Mob mob, Set<?> targets,
        float maxPathLength, int reachRange, float maxVisitedNodesMultiplier,
        CallbackInfoReturnable<Path> cir
    ) {
        ip_avoidance = PortalAvoidance.create(mob, maxPathLength);
    }
    
    // All node evaluators go through this call, including the swimming and flying ones.
    @WrapOperation(
        method = "findPath(Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/world/level/pathfinder/Node;Ljava/util/Map;FIF)Lnet/minecraft/world/level/pathfinder/Path;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/pathfinder/NodeEvaluator;getNeighbors([Lnet/minecraft/world/level/pathfinder/Node;Lnet/minecraft/world/level/pathfinder/Node;)I"
        )
    )
    private int ip_skipPortalSteps(
        NodeEvaluator evaluator, Node[] neighbors, Node current, Operation<Integer> original
    ) {
        int count = original.call(evaluator, neighbors, current);
        return ip_avoidance == null ? count : ip_avoidance.filter(neighbors, count, current);
    }
}
