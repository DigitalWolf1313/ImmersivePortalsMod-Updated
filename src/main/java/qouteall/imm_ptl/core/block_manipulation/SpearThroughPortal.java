package qouteall.imm_ptl.core.block_manipulation;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalUtils;
import qouteall.q_misc_util.my_util.RayTraceResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Continues the server side spear trace through portals.
 * Only the server thread uses this.
 */
public class SpearThroughPortal {
    private record Chain(ServerPlayer player, List<Portal> portals) {}
    
    // Holds the targets of the latest trace, which vanilla stabs right after tracing.
    private static final Map<Entity, Chain> targets = new HashMap<>();
    
    public static Either<BlockHitResult, Collection<EntityHitResult>> trace(
        ServerPlayer player, AttackRange range, Predicate<Entity> matching,
        ClipContext.Block clipType,
        Either<BlockHitResult, Collection<EntityHitResult>> vanillaResult
    ) {
        targets.clear();
        if (!BlockManipulationServer.canDoCrossPortalInteractionEvent.invoker().test(player)) {
            return vanillaResult;
        }
        
        ServerLevel world = (ServerLevel) player.level();
        Vec3 dir = player.getHeadLookAngle();
        Vec3 origin = player.getEyePosition();
        double min = range.effectiveMinRange(player);
        double max = range.effectiveMaxRange(player)
            + Math.max(0.0, player.getKnownMovement().dot(dir));
        
        List<Portal> chain = new ArrayList<>();
        List<EntityHitResult> hits = new ArrayList<>();
        
        for (int layer = 0; layer <= BlockManipulationServer.MAX_PORTAL_LAYERS; layer++) {
            Vec3 end = origin.add(dir.scale(max));
            Optional<Pair<Portal, RayTraceResult>> portalHit = PortalUtils.raytracePortals(
                world, origin, end, true, p -> p.isInteractableBy(player)
            );
            if (layer == 0 && portalHit.isEmpty()) {
                return vanillaResult;
            }
            if (portalHit.isPresent()) {
                end = portalHit.get().getSecond().hitPos();
            }
            
            BlockHitResult blockHit = world.clipIncludingBorder(new ClipContext(
                origin, end, clipType, ClipContext.Fluid.NONE, player
            ));
            boolean blocked = blockHit.getType() != HitResult.Type.MISS;
            if (blocked) {
                end = blockHit.getLocation();
            }
            
            double length = origin.distanceTo(end);
            if (length > min) {
                Vec3 from = origin.add(dir.scale(min));
                float margin = range.hitboxMargin();
                AABB area = AABB.ofSize(from, margin, margin, margin)
                    .expandTowards(end.subtract(from)).inflate(1.0);
                for (EntityHitResult hit : ProjectileUtil.getManyEntityHitResult(
                    world, player, from, end, area, matching, margin, clipType, true, true
                )) {
                    Entity entity = hit.getEntity();
                    Chain targetChain = new Chain(player, List.copyOf(chain));
                    // The nearest route wins when a target is seen on several layers.
                    if (targets.putIfAbsent(entity, targetChain) == null) {
                        hits.add(hit);
                        if (entity instanceof EnderDragonPart part) {
                            targets.putIfAbsent(part.parentMob, targetChain);
                        }
                    }
                }
            }
            
            if (blocked || portalHit.isEmpty()) {
                break;
            }
            
            Portal portal = portalHit.get().getFirst();
            chain.add(portal);
            double scale = portal.getScale();
            dir = portal.transformLocalVecNonScale(dir).normalize();
            origin = portal.transformPoint(end).add(dir.scale(0.001));
            min = Math.max(0.0, min - length) * scale;
            max = (max - length) * scale;
            world = (ServerLevel) portal.getDestWorld();
        }
        
        return hits.isEmpty() ?
            Either.left(BlockHitResult.miss(
                origin, player.getDirection(), net.minecraft.core.BlockPos.containing(origin)
            )) :
            Either.right(hits);
    }
    
    /**
     * Runs the stab with the player relocated to the target's side,
     * so knockback and damage direction are correct.
     */
    public static boolean stab(ServerPlayer player, Entity target, java.util.function.BooleanSupplier action) {
        Chain chain = targets.get(target);
        if (chain == null || chain.player() != player || chain.portals().isEmpty()) {
            return action.getAsBoolean();
        }
        
        boolean[] result = new boolean[1];
        BlockManipulationServer.withPlayerRelocatedThroughPortals(
            player, chain.portals(), (ServerLevel) target.level(),
            () -> result[0] = action.getAsBoolean()
        );
        return result[0];
    }
    
    /**
     * Rotates the target's motion into the attacker's frame for the relative speed check.
     */
    public static Vec3 toAttackerFrame(Entity target, Vec3 motion) {
        Chain chain = targets.get(target);
        if (chain != null) {
            for (int i = chain.portals().size() - 1; i >= 0; i--) {
                motion = chain.portals().get(i).inverseTransformLocalVecNonScale(motion);
            }
        }
        return motion;
    }
}
