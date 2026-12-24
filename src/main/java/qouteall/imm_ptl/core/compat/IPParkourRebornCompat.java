package qouteall.imm_ptl.core.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalUtils;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Lets the Parkour Reborn grappler aim through portals.
 * Parkour Reborn is not on the compile classpath, so its classes are reached by reflection.
 */
public class IPParkourRebornCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("IP/ParkourRebornGrapple");
    
    // Parkour Reborn grapples at most this many studs away.
    private static final double RANGE_STUDS = 300.0;
    private static final int MAX_PORTAL_LAYER = 5;
    
    private static long lastDebugLogTime = 0;
    private static boolean initialized = false;
    private static boolean available = false;
    private static Class<?> targetClass;
    private static Method toStudsMethod;
    private static Method toBlocksXZMethod;
    
    private static synchronized boolean init() {
        if (initialized) {
            return available;
        }
        initialized = true;
        
        try {
            targetClass = Class.forName("play.parkourreborn.core.sim.Grappler$Target");
            Class<?> unitsClass = Class.forName("play.parkourreborn.core.movement.Units");
            toStudsMethod = unitsClass.getMethod("toStuds", Vec3.class);
            toBlocksXZMethod = unitsClass.getMethod("toBlocksXZ", double.class);
            available = true;
        }
        catch (Throwable e) {
            LOGGER.error("Cannot hook Parkour Reborn grappler, portal grappling is disabled", e);
        }
        
        return available;
    }
    
    /**
     * Returns a grappler target behind the portals on the crosshair ray.
     * Returns null when the ray crosses no portal or no block is hit behind it.
     */
    @Nullable
    public static Object findTargetThroughPortals(Minecraft client, LocalPlayer player) {
        ClientLevel level = client.level;
        if (level == null || !init()) {
            return null;
        }
        
        try {
            return findTargetThroughPortalsImpl(client, player, level);
        }
        catch (Throwable e) {
            LOGGER.error("Portal grappler targeting failed", e);
            return null;
        }
    }
    
    @Nullable
    private static Object findTargetThroughPortalsImpl(
        Minecraft client, LocalPlayer player, ClientLevel level
    ) throws ReflectiveOperationException {
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double range = (double) toBlocksXZMethod.invoke(null, RANGE_STUDS);
        
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        Vec3 forward = player.getViewVector(partialTick);
        Vec3 eye = player.getEyePosition(partialTick);
        
        // The camera can be behind the player. Portals between the camera and the player are ignored.
        double alongside = Mth.clamp(eye.subtract(cameraPos).dot(forward), 0.0, range);
        Vec3 start = cameraPos.add(forward.scale(alongside));
        
        PortalUtils.PortalAwareRaytraceResult result = PortalUtils.portalAwareRayTraceFull(
            level, start, forward, range - alongside, player,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
            new ArrayList<>(), MAX_PORTAL_LAYER
        );
        
        if (result == null || result.portalsPassingThrough().isEmpty()) {
            return null;
        }
        
        BlockHitResult hit = result.hitResult();
        if (hit.getType() != HitResult.Type.BLOCK
            || result.world().getBlockState(hit.getBlockPos()).is(Blocks.BARRIER)
        ) {
            return null;
        }
        
        PortalGrappleTarget target = new PortalGrappleTarget(
            result.portalsPassingThrough(), hit.getLocation()
        );
        
        // TODO remove debug logging
        long now = System.currentTimeMillis();
        if (now - lastDebugLogTime > 1000) {
            lastDebugLogTime = now;
            LOGGER.info(
                "Portal grapple target found. portals={} hit={} virtual={}",
                result.portalsPassingThrough().size(), hit.getLocation(), target.resolvePoint(player)
            );
        }
        
        return Proxy.newProxyInstance(
            targetClass.getClassLoader(), new Class<?>[]{targetClass}, target
        );
    }
    
    /**
     * The real hit point is in the dimension behind the last portal.
     * The target reports the point in the frame of the dimension that the player is currently in.
     * Before the player goes through a portal, that is a virtual point behind the portal.
     * After the player has gone through it, that is the real hit point.
     */
    private static class PortalGrappleTarget implements InvocationHandler {
        private final List<Portal> portals;
        private final Vec3 realHitPos;
        
        // dimensions[i] is the dimension of the frame after passing i portals.
        private final List<ResourceKey<Level>> dimensions = new ArrayList<>();
        
        // The number of portals the player is considered to have passed.
        private int stage = 0;
        
        private PortalGrappleTarget(List<Portal> portals, Vec3 realHitPos) {
            this.portals = List.copyOf(portals);
            this.realHitPos = realHitPos;
            
            dimensions.add(this.portals.get(0).level().dimension());
            for (Portal portal : this.portals) {
                dimensions.add(portal.getDestDim());
            }
        }
        
        private Vec3 resolvePoint(@Nullable LocalPlayer player) {
            if (player != null) {
                ResourceKey<Level> currentDim = player.level().dimension();
                if (dimensions.get(stage) != currentDim) {
                    for (int i = stage + 1; i < dimensions.size(); i++) {
                        if (dimensions.get(i) == currentDim) {
                            stage = i;
                            break;
                        }
                    }
                }
            }
            
            Vec3 point = realHitPos;
            for (int i = portals.size() - 1; i >= stage; i--) {
                point = portals.get(i).inverseTransformPoint(point);
            }
            return point;
        }
        
        private boolean isValid() {
            for (Portal portal : portals) {
                if (portal.isRemoved()) {
                    return false;
                }
            }
            return true;
        }
        
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "point":
                    return toStudsMethod.invoke(null, resolvePoint(Minecraft.getInstance().player));
                case "valid":
                    return isValid();
                case "character":
                    return false;
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return "PortalGrappleTarget" + realHitPos;
                default:
                    throw new UnsupportedOperationException(method.getName());
            }
        }
    }
}
