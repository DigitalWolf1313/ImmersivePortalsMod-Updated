package qouteall.imm_ptl.core.mob_ai;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ducks.IEMob_PortalAI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * Makes paths go around the portals that a mob does not want to use.
 * Only entering a portal from its front is blocked, so a mob that stands inside one can always leave.
 */
public final class PortalAvoidance {
    private static final double EPSILON = 1.0e-3;
    
    private final Mob mob;
    private final List<Portal> portals;
    
    private PortalAvoidance(Mob mob, List<Portal> portals) {
        this.mob = mob;
        this.portals = portals;
    }
    
    /**
     * @return the portals that the mob has to avoid within the range.
     * Returns null when there is none.
     */
    public static @Nullable PortalAvoidance create(Mob mob, double range) {
        if (!IPGlobal.enableCrossPortalMobAI || mob.level().isClientSide()) {
            return null;
        }
        List<Portal> portals = new ArrayList<>(McHelper.findEntitiesRough(
            Portal.class, mob.level(), mob.position(), (int) Math.ceil(range / 16) + 1, p -> true
        ));
        portals.addAll(GlobalPortalStorage.getGlobalPortals(mob.level()));
        
        Portal wanted = wantedPortal(mob);
        // A rider steers the navigation of its vehicle.
        Portal riderWanted = mob.getFirstPassenger() instanceof Mob rider ? wantedPortal(rider) : null;
        
        portals.removeIf(p -> p == wanted || p == riderWanted || p.isRemoved() ||
            !p.getPortalShape().isPlanar() || !p.canTeleportEntity(mob) ||
            p.getDistanceToNearestPointInPortal(mob.position()) > range
        );
        return portals.isEmpty() ? null : new PortalAvoidance(mob, portals);
    }
    
    private static @Nullable Portal wantedPortal(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        return state == null ? null : state.link;
    }
    
    /** Removes the neighbors that are reached through a portal, and returns the new count. */
    public int filter(Node[] neighbors, int count, Node current) {
        Vec3 from = feetAt(current);
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (!enters(from, feetAt(neighbors[i]))) {
                neighbors[kept++] = neighbors[i];
            }
        }
        return kept;
    }
    
    /** Where the feet of the mob are when it stands on the node. */
    private Vec3 feetAt(Node node) {
        double offset = (int) (mob.getBbWidth() + 1.0F) * 0.5;
        return new Vec3(node.x + offset, node.y, node.z + offset);
    }
    
    /** Whether moving the feet of the mob straight between the positions enters a portal. */
    public boolean enters(Vec3 from, Vec3 to) {
        Vec3 halfHeight = new Vec3(0, mob.getBbHeight() / 2, 0);
        Vec3 start = from.add(halfHeight);
        Vec3 end = to.add(halfHeight);
        for (Portal portal : portals) {
            Vec3 origin = portal.getOriginPos();
            double before = start.subtract(origin).dot(portal.getNormal());
            double after = end.subtract(origin).dot(portal.getNormal());
            // The nether portal plane goes through block centers, so reaching the plane counts.
            if (before <= EPSILON || after >= EPSILON) {
                continue;
            }
            Vec3 offset = start.lerp(end, Math.min(1, before / (before - after))).subtract(origin);
            Vec3 axisH = portal.getAxisH();
            double reachH = Math.abs(axisH.y) > 0.9 ? mob.getBbHeight() / 2 : mob.getBbWidth() / 2;
            if (Math.abs(offset.dot(portal.getAxisW())) < portal.getWidth() / 2 &&
                Math.abs(offset.dot(axisH)) < portal.getHeight() / 2 + reachH - EPSILON
            ) {
                return true;
            }
        }
        return false;
    }
}
