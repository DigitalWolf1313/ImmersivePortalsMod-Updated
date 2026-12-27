package qouteall.imm_ptl.core.mob_ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.portal.Portal;

/** Geometry of a mob using one portal. */
final class PortalRoute {
    private static final double MAX_SIGHT_DISTANCE = 128;
    
    static boolean isUsable(Mob mob, Portal portal) {
        if (portal.isRemoved() || portal.level() != mob.level()) {
            return false;
        }
        if (!portal.isVisible() || !portal.getPortalShape().isPlanar() || !portal.canTeleportEntity(mob)) {
            return false;
        }
        Level destination = portal.getDestinationWorld();
        return destination != null &&
            mob.canChangeDimensions(mob.level(), destination) &&
            isInFront(portal, mob.getEyePosition());
    }
    
    /** The tolerance keeps the portal usable while the mob is in the middle of crossing it. */
    static boolean isInFront(Portal portal, Vec3 point) {
        return point.subtract(portal.getOriginPos()).dot(portal.getNormal()) > -0.5;
    }
    
    /**
     * @return the feet position on the portal plane where the body fits and is closest to it.
     */
    static Vec3 entryPoint(Portal portal, Entity body, boolean atBottom) {
        Vec3 origin = portal.getOriginPos();
        Vec3 axisW = portal.getAxisW();
        Vec3 axisH = portal.getAxisH();
        Vec3 offset = body.position().subtract(origin);
        double margin = body.getBbWidth() / 2 + 0.05;
        
        double x = clampCentered(offset.dot(axisW), portal.getWidth() / 2 - margin);
        double y;
        if (Math.abs(axisH.y) > 0.9) {
            double bottom = origin.y - portal.getHeight() / 2 + 0.01;
            double top = origin.y + portal.getHeight() / 2 - body.getBbHeight();
            double feetY = atBottom ? bottom : Mth.clamp(body.getY(), bottom, Math.max(bottom, top));
            y = (feetY - origin.y) / axisH.y;
        }
        else {
            y = clampCentered(offset.dot(axisH), portal.getHeight() / 2 - margin);
        }
        
        return origin.add(axisW.scale(x)).add(axisH.scale(y));
    }
    
    private static double clampCentered(double value, double limit) {
        return limit <= 0 ? 0 : Mth.clamp(value, -limit, limit);
    }
    
    /** The block that the pathfinder walks to in order to enter the portal. */
    static BlockPos approachBlock(Portal portal, Entity body) {
        Vec3 entry = entryPoint(portal, body, true);
        return BlockPos.containing(entry.add(portal.getNormal().scale(0.1)).add(0, 0.1, 0));
    }
    
    /** Walking distance estimate through the portal, measured on the mob's side of the portal. */
    static double length(Entity body, Portal portal, Vec3 targetPos) {
        Vec3 entry = entryPoint(portal, body, false);
        return body.position().distanceTo(entry) +
            portal.transformPoint(entry).distanceTo(targetPos) / portal.getScale();
    }
    
    /** Whether walking straight from the mob to the point goes through the portal opening. */
    static boolean goesThroughOpening(Portal portal, Entity body, Vec3 point) {
        Vec3 halfHeight = new Vec3(0, body.getBbHeight() / 2, 0);
        Vec3 hit = portal.rayTrace(body.position().add(halfHeight), point.add(halfHeight));
        if (hit == null) {
            return false;
        }
        double x = hit.subtract(portal.getOriginPos()).dot(portal.getAxisW());
        return Math.abs(x) <= portal.getWidth() / 2 - body.getBbWidth() / 2;
    }
    
    /** Whether the mob can see the target's eyes or body through the portal. */
    static boolean canSee(Mob mob, Portal portal, LivingEntity target) {
        Vec3 from = mob.getEyePosition();
        Vec3[] points = {target.getEyePosition(), target.position().add(0, target.getBbHeight() / 2, 0)};
        
        for (Vec3 point : points) {
            Vec3 apparent = portal.inverseTransformPoint(point);
            if (from.distanceTo(apparent) > MAX_SIGHT_DISTANCE) {
                continue;
            }
            Vec3 hit = portal.rayTrace(from, apparent);
            if (hit == null || !isClear(mob.level(), from, hit, mob)) {
                continue;
            }
            Vec3 exit = portal.transformPoint(hit);
            Vec3 start = exit.add(point.subtract(exit).normalize().scale(0.01));
            if (isClear(portal.getDestinationWorld(), start, point, mob)) {
                return true;
            }
        }
        return false;
    }
    
    /** An unloaded chunk blocks the sight, because clipping into it would load it synchronously. */
    private static boolean isClear(Level level, Vec3 from, Vec3 to, Entity viewer) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 8));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            if (serverLevel.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(point.x), SectionPos.blockToSectionCoord(point.z)
            ) == null) {
                return false;
            }
        }
        return level.clip(new ClipContext(
            from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer
        )).getType() == HitResult.Type.MISS;
    }
}
