package qouteall.imm_ptl.core.teleportation;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.collision.CollisionHelper;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.ducks.IEInterpolationHandler;
import qouteall.imm_ptl.core.mixin.client.accessor.IELivingEntityInterpolation;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Client-side handling of non-player entities that the server teleports through a portal.
 * The interpolated client entity can still be short of the portal when the teleport arrives.
 * The handoff is delayed until the entity reaches the portal, so that it does not visibly jump.
 */
@Environment(EnvType.CLIENT)
public class ClientEntityPortalHandoff {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    private static final int MAX_HANDOFF_TICKS = 6;
    static final int INTERPOLATION_STEPS = 3;
    
    // The velocity limit is in blocks per tick.
    private static final double MAX_HANDOFF_SPEED = 15;
    
    // The mapped client position may differ from the server position by this many blocks plus a share of the speed.
    // A larger error can mean that the entity was just tracked.
    private static final double ERROR_ALLOWANCE_BASE = 8;
    private static final double ERROR_ALLOWANCE_PER_SPEED = 20;
    
    // An interpolation target closer than this to the entity counts as already reached.
    static final double LERP_TARGET_EPSILON_SQR = 1.0E-12;
    
    private static final Map<Integer, ArrayDeque<PendingEntityTeleport>> pendingEntityTeleports = new HashMap<>();
    
    // An entity that waits for more handoffs than this is too far behind the server to catch up smoothly.
    private static final int MAX_QUEUED_HANDOFFS = 6;
    
    // Replayed packets must not be deferred again by the handoffs that are still queued.
    private static boolean replayingPackets;
    
    private static final Map<Integer, PendingCrossDimensionEntityTeleport> pendingCrossDimensionEntityTeleports = new HashMap<>();
    
    // The cross-dimension preparation can be processed after the destination entity is added.
    // The source entity therefore gets a short grace period before it is discarded as a duplicate.
    private static final int DUPLICATE_REMOVAL_GRACE_TICKS = 2;
    
    private static final List<DuplicateRemoval> pendingDuplicateRemovals = new ArrayList<>();
    
    private static class DuplicateRemoval {
        final ClientLevel world;
        final Entity entity;
        int ticksLeft = DUPLICATE_REMOVAL_GRACE_TICKS;
        boolean removalReceived;
        
        DuplicateRemoval(ClientLevel world, Entity entity) {
            this.world = world;
            this.entity = entity;
        }
    }
    
    private interface PendingHandoff {
        /**
         * Advances the wait by one tick and returns whether the handoff should finish now.
         */
        boolean shouldFinish();
        
        void finish();
    }
    
    private static class PendingCrossDimensionEntityTeleport implements PendingHandoff {
        final Entity sourceEntity;
        final Portal portal;
        final ResourceKey<Level> destination;
        int ticks;
        boolean removalReceived;
        
        PendingCrossDimensionEntityTeleport(Entity sourceEntity, Portal portal, ResourceKey<Level> destination) {
            this.sourceEntity = sourceEntity;
            this.portal = portal;
            this.destination = destination;
        }
        
        /**
         * Returns the destination entity that corresponds to the source entity.
         * Returns null when the destination world has not received it yet.
         */
        @Nullable
        Entity findDestinationEntity() {
            ClientLevel destinationWorld = ClientWorldLoader.getOptionalWorld(destination);
            if (destinationWorld == null) return null;
            
            Entity entity = destinationWorld.getEntity(sourceEntity.getId());
            return entity != null && entity.getUUID().equals(sourceEntity.getUUID()) ? entity : null;
        }
        
        @Override
        public boolean shouldFinish() {
            ++ticks;
            boolean destinationReady = findDestinationEntity() != null;
            boolean crossed = hasCrossedPlane(portal, sourceEntity);
            
            // The transferred render history already covers the crossing frame.
            // Waiting another tick would let the source reach its lerp target and visibly stop.
            return sourceEntity.isRemoved() || portal.isRemoved() ||
                (crossed && destinationReady) || ticks >= MAX_HANDOFF_TICKS;
        }
        
        @Override
        public void finish() {
            pendingCrossDimensionEntityTeleports.remove(sourceEntity.getId(), this);
            Entity destinationEntity = findDestinationEntity();
            if (!sourceEntity.isRemoved() && !portal.isRemoved() && destinationEntity != null) {
                ClientEntityRenderStateTransfer.transfer(sourceEntity, destinationEntity, portal);
            }
            ClientLevel sourceWorld = (ClientLevel) sourceEntity.level();
            if (removalReceived && sourceWorld.getEntity(sourceEntity.getId()) == sourceEntity) {
                sourceWorld.removeEntity(sourceEntity.getId(), Entity.RemovalReason.CHANGED_DIMENSION);
            }
        }
    }
    
    private static class PendingEntityTeleport implements PendingHandoff {
        final Entity entity;
        final Portal portal;
        final Runnable teleport;
        final Vec3 sourceTarget;
        final double speed;
        final List<Packet<ClientGamePacketListener>> packets = new ArrayList<>();
        int ticks;
        
        PendingEntityTeleport(Entity entity, Portal portal, Runnable teleport, Vec3 sourceTarget, double speed) {
            this.entity = entity;
            this.portal = portal;
            this.teleport = teleport;
            this.sourceTarget = sourceTarget;
            this.speed = speed;
        }
        
        /**
         * Makes the entity move on to the server's position through this portal.
         * It is called when all earlier handoffs of the entity are done, because then the entity is in the source frame.
         * Without it the entity would stop at its last interpolation target and wait for the timeout.
         */
        void activate() {
            if (isDue() || !passesThroughPortal(entity, portal, sourceTarget)) return;
            setInterpolationTarget(
                entity, getApproachTarget(entity, sourceTarget, speed),
                entity.getYRot(), entity.getXRot(), INTERPOLATION_STEPS
            );
        }
        
        @Override
        public boolean shouldFinish() {
            return isDue() || ++ticks >= MAX_HANDOFF_TICKS;
        }
        
        /**
         * Returns whether the entity has reached the portal or can no longer be handed off.
         */
        boolean isDue() {
            return entity.isRemoved() || portal.isRemoved() || hasCrossedPlane(portal, entity);
        }
        
        @Override
        public void finish() {
            ArrayDeque<PendingEntityTeleport> queue = pendingEntityTeleports.get(entity.getId());
            if (queue != null) {
                queue.remove(this);
                if (queue.isEmpty()) pendingEntityTeleports.remove(entity.getId());
            }
            if (entity.isRemoved() || entity.level().getEntity(entity.getId()) != entity) return;
            LOGGER.debug("Finishing entity portal handoff: id={} ticks={} distance={} queuedPackets={} stillQueued={}",
                entity.getId(), ticks, portal.getDistanceToPlane(entity.getEyePosition()), packets.size(),
                queue == null ? 0 : queue.size());
            teleport.run();
            ClientPacketListener listener = ClientTeleportationManager.client.getConnection();
            if (listener != null) {
                replayingPackets = true;
                try {
                    ClientWorldLoader.withSwitchedWorldFailSoft(entity.level().dimension(), () -> {
                        for (Packet<ClientGamePacketListener> packet : packets) packet.handle(listener);
                    });
                }
                finally {
                    replayingPackets = false;
                }
            }
            
            PendingEntityTeleport next = queue == null ? null : queue.peekFirst();
            if (next != null) next.activate();
        }
    }
    
    /**
     * The state of a same-dimension teleport as the server sent it.
     * The portal transform is read once when the teleport arrives,
     * so a delayed handoff is not affected by later portal animation.
     */
    private record ServerHandoff(
        Vec3 pos, float yaw, float pitch, float headYaw, float oldYaw, float oldPitch, double speed,
        Function<Vec3, Vec3> transformPoint, Function<Vec3, Vec3> transformVec
    ) {}
    
    public static void tick() {
        tickPending(pendingCrossDimensionEntityTeleports);
        tickPendingEntityTeleports();
        tickDuplicateRemovals();
    }
    
    /**
     * Only the oldest handoff of an entity waits on a timeout.
     * The later ones belong to portals that the entity reaches after it has been mapped through the earlier ones.
     */
    private static void tickPendingEntityTeleports() {
        if (pendingEntityTeleports.isEmpty()) return;
        
        for (ArrayDeque<PendingEntityTeleport> queue : new ArrayList<>(pendingEntityTeleports.values())) {
            PendingEntityTeleport head = queue.peekFirst();
            if (head == null || !head.shouldFinish()) continue;
            
            head.finish();
            
            // A loop shorter than the distance moved in one tick can make several handoffs due at once.
            while ((head = queue.peekFirst()) != null && head.isDue()) {
                head.finish();
            }
        }
    }
    
    private static void tickDuplicateRemovals() {
        if (pendingDuplicateRemovals.isEmpty()) return;
        
        Iterator<DuplicateRemoval> iterator = pendingDuplicateRemovals.iterator();
        while (iterator.hasNext()) {
            DuplicateRemoval duplicate = iterator.next();
            int entityId = duplicate.entity.getId();
            
            if (duplicate.entity.isRemoved() || duplicate.world.getEntity(entityId) != duplicate.entity) {
                iterator.remove();
                continue;
            }
            if (preserveSourceEntity(duplicate.world, entityId)) {
                iterator.remove();
                continue;
            }
            if (--duplicate.ticksLeft > 0) continue;
            
            iterator.remove();
            duplicate.world.removeEntity(entityId, Entity.RemovalReason.DISCARDED);
        }
    }
    
    private static void tickPending(Map<Integer, ? extends PendingHandoff> pendingMap) {
        if (pendingMap.isEmpty()) return;
        
        for (PendingHandoff pending : new ArrayList<PendingHandoff>(pendingMap.values())) {
            if (pending.shouldFinish()) {
                pending.finish();
            }
        }
    }
    
    public static void clear() {
        pendingEntityTeleports.clear();
        pendingCrossDimensionEntityTeleports.clear();
        pendingDuplicateRemovals.clear();
    }
    
    /**
     * Discards the entity with the given id in the world after a same-id entity is added to another world.
     * The discard is delayed so that a late cross-dimension preparation can still take over the entity.
     */
    public static void discardDuplicateEntity(ClientLevel world, int entityId) {
        Entity entity = world.getEntity(entityId);
        if (entity == null || preserveSourceEntity(world, entityId)) return;
        if (findDuplicateRemoval(world, entityId) != null) return;
        
        pendingDuplicateRemovals.add(new DuplicateRemoval(world, entity));
    }
    
    @Nullable
    private static DuplicateRemoval findDuplicateRemoval(ClientLevel world, int entityId) {
        for (DuplicateRemoval duplicate : pendingDuplicateRemovals) {
            if (duplicate.world == world && duplicate.entity.getId() == entityId) return duplicate;
        }
        return null;
    }
    
    public static boolean preserveSourceEntity(ClientLevel world, int entityId) {
        PendingCrossDimensionEntityTeleport pending = pendingCrossDimensionEntityTeleports.get(entityId);
        return pending != null && pending.sourceEntity.level() == world &&
            world.getEntity(entityId) == pending.sourceEntity;
    }
    
    public static boolean deferSourceEntityRemoval(ClientLevel world, int entityId) {
        if (!preserveSourceEntity(world, entityId)) {
            DuplicateRemoval duplicate = findDuplicateRemoval(world, entityId);
            if (duplicate == null) return false;
            // The duplicate discard removes the entity when the grace period ends.
            duplicate.removalReceived = true;
            return true;
        }
        pendingCrossDimensionEntityTeleports.get(entityId).removalReceived = true;
        return true;
    }
    
    public static boolean hideDestinationEntity(Entity entity) {
        PendingCrossDimensionEntityTeleport pending = pendingCrossDimensionEntityTeleports.get(entity.getId());
        return pending != null && entity != pending.sourceEntity && entity.level().dimension().equals(pending.destination);
    }
    
    /**
     * Returns the portal that the entity is waiting to be handed off through.
     * Returns null when the entity has no handoff that is still waiting.
     */
    @Nullable
    public static Portal getPendingHandoffPortal(Entity entity) {
        ArrayDeque<PendingEntityTeleport> queue = pendingEntityTeleports.get(entity.getId());
        PendingEntityTeleport head = queue == null ? null : queue.peekFirst();
        if (head != null && head.entity == entity && !head.portal.isRemoved()) {
            return head.portal;
        }
        
        PendingCrossDimensionEntityTeleport crossDimension = pendingCrossDimensionEntityTeleports.get(entity.getId());
        if (crossDimension != null && crossDimension.sourceEntity == entity && !crossDimension.portal.isRemoved()) {
            return crossDimension.portal;
        }
        return null;
    }
    
    /**
     * Returns the entities that are waiting to be handed off through a portal.
     */
    public static List<Entity> getPendingHandoffEntities() {
        if (pendingEntityTeleports.isEmpty() && pendingCrossDimensionEntityTeleports.isEmpty()) {
            return List.of();
        }
        
        List<Entity> result = new ArrayList<>();
        for (ArrayDeque<PendingEntityTeleport> queue : pendingEntityTeleports.values()) {
            PendingEntityTeleport head = queue.peekFirst();
            if (head != null && !head.entity.isRemoved()) {
                result.add(head.entity);
            }
        }
        for (PendingCrossDimensionEntityTeleport pending : pendingCrossDimensionEntityTeleports.values()) {
            if (!pending.sourceEntity.isRemoved()) {
                result.add(pending.sourceEntity);
            }
        }
        return result;
    }
    
    public static boolean deferEntityMovementPacket(Entity entity, Packet<ClientGamePacketListener> packet) {
        if (replayingPackets) return false;
        
        ArrayDeque<PendingEntityTeleport> queue = pendingEntityTeleports.get(entity.getId());
        PendingEntityTeleport newest = queue == null ? null : queue.peekLast();
        if (newest == null) return false;
        // A packet is relative to the newest teleport the server has sent.
        newest.packets.add(packet);
        return true;
    }
    
    /**
     * Returns the interpolation target that moves the entity toward the target at least at the given speed.
     * An interpolation covers an equal share of the remaining distance every tick,
     * so a target that is near would make the entity slower than the server's motion.
     * The extended target lies beyond the portal, so the leftover motion continues through the crossing.
     */
    private static Vec3 getApproachTarget(Entity entity, Vec3 target, double speed) {
        Vec3 offset = target.subtract(entity.position());
        double distance = offset.length();
        double minDistance = Math.min(speed, MAX_HANDOFF_SPEED) * INTERPOLATION_STEPS;
        if (distance < 1.0E-6 || distance >= minDistance) return target;
        return entity.position().add(offset.scale(minDistance / distance));
    }
    
    public static void setInterpolationTarget(Entity entity, Vec3 target, float yaw, float pitch, int steps) {
        InterpolationHandler interpolation = entity.getInterpolation();
        if (interpolation instanceof IEInterpolationHandler duck) {
            duck.ip_interpolateTo(target, yaw, pitch, steps);
        }
    }
    
    static float getLerpTargetYRot(Entity entity) {
        InterpolationHandler interpolation = entity.getInterpolation();
        PositionAndRotation target = interpolation != null ? interpolation.target() : null;
        return target != null ? target.yRot() : entity.getYRot();
    }
    
    static float getLerpTargetXRot(Entity entity) {
        InterpolationHandler interpolation = entity.getInterpolation();
        PositionAndRotation target = interpolation != null ? interpolation.target() : null;
        return target != null ? target.xRot() : entity.getXRot();
    }
    
    static Vec3 getLerpTarget(Entity entity) {
        InterpolationHandler interpolation = entity.getInterpolation();
        PositionAndRotation target = interpolation != null ? interpolation.target() : null;
        return target != null ? target.position() : entity.position();
    }
    
    static int getRemainingInterpolationSteps(Entity entity) {
        InterpolationHandler interpolation = entity.getInterpolation();
        if (interpolation instanceof IEInterpolationHandler duck) {
            return duck.ip_getRemainingSteps();
        }
        return getLerpTarget(entity).distanceToSqr(entity.position()) > LERP_TARGET_EPSILON_SQR ?
            INTERPOLATION_STEPS : 0;
    }
    
    /**
     * Updates the entity's portal collision entries.
     * Entries that refer to portals near a previous position can clip the moved entity against the wrong portal.
     * The portals at the new position are registered immediately,
     * so the cross-portal entity rendering is active on the first frame after the move.
     */
    static void refreshPortalCollision(Entity entity) {
        PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
        if (collisionHandler != null) {
            collisionHandler.update(entity);
        }
        CollisionHelper.notifyCollidingPortalsForEntity(entity);
        CrossPortalEntityRenderer.onEntityMoved(entity);
    }
    
    private static boolean hasCrossedPlane(Portal portal, Entity entity) {
        return portal.getDistanceToPlane(entity.getEyePosition()) <= 0;
    }
    
    /**
     * Returns whether moving the entity to the source-side target passes through the portal.
     */
    private static boolean passesThroughPortal(Entity entity, Portal portal, Vec3 sourceTarget) {
        Vec3 eyeOffset = entity.getEyePosition().subtract(entity.position());
        return portal.rayTrace(entity.getEyePosition(), sourceTarget.add(eyeOffset)) != null;
    }
    
    /**
     * Returns the portal from the entities of the world or from its global portals.
     * Returns null when no portal with the given UUID is found.
     */
    @Nullable
    private static Portal findPortal(ClientLevel world, int portalId, UUID portalUuid) {
        if (world.getEntity(portalId) instanceof Portal portal && portal.getUUID().equals(portalUuid)) {
            return portal;
        }
        
        List<Portal> globalPortals = CHelper.getClientGlobalPortal(world);
        if (globalPortals == null) return null;
        
        for (Portal globalPortal : globalPortals) {
            if (globalPortal.getUUID().equals(portalUuid)) {
                return globalPortal;
            }
        }
        return null;
    }
    
    private static void applyEntityPosThroughPortal(ResourceKey<Level> dim, int entityId, ServerHandoff handoff) {
        ClientLevel world = ClientWorldLoader.getWorld(dim);
        Entity entity = world.getEntity(entityId);
        if (entity == null) return;
        
        Vec3 curPos = entity.position();
        Vec3 lastTickPos = new Vec3(entity.xo, entity.yo, entity.zo);
        Vec3 lerpTarget = getLerpTarget(entity);
        float lerpYaw = getLerpTargetYRot(entity);
        float lerpPitch = getLerpTargetXRot(entity);
        Vec3 velocity = entity.getDeltaMovement();
        Vec3 newVelocity = handoff.transformVec().apply(velocity);
        if (newVelocity.length() > MAX_HANDOFF_SPEED) {
            newVelocity = newVelocity.normalize().scale(MAX_HANDOFF_SPEED);
        }
        int remainingSteps = lerpTarget.distanceToSqr(curPos) > LERP_TARGET_EPSILON_SQR ?
            getRemainingInterpolationSteps(entity) : 0;
        
        Vec3 mappedCurPos = handoff.transformPoint().apply(curPos);
        double error = mappedCurPos.distanceTo(handoff.pos());
        double allowedError = ERROR_ALLOWANCE_BASE +
            ERROR_ALLOWANCE_PER_SPEED * Math.max(handoff.speed(), velocity.length());
        
        LOGGER.debug("Entity portal update: id={} clientPos={} clientTarget={} mappedPos={} serverPos={} error={} limit={}",
            entityId, curPos, lerpTarget, mappedCurPos, handoff.pos(), error, allowedError);
        
        if (error > allowedError) {
            ClientTeleportationManager.RemoteCallables.updateEntityPos(
                dim, entityId, handoff.pos(), handoff.yaw(), handoff.pitch(), handoff.headYaw()
            );
            entity.lerpMotion(newVelocity);
            return;
        }
        
        float deltaYaw = handoff.yaw() - handoff.oldYaw();
        float deltaPitch = handoff.pitch() - handoff.oldPitch();
        
        McHelper.setPosAndLastTickPos(
            entity,
            mappedCurPos,
            handoff.transformPoint().apply(lastTickPos)
        );
        ClientCapeStateTransfer.transfer(entity, entity, curPos, lastTickPos, handoff.transformVec()::apply);
        McHelper.updateBoundingBox(entity);
        refreshPortalCollision(entity);
        
        // This matches the server's reset base before the queued movement is replayed.
        // The render position intentionally retains its interpolation lag.
        entity.syncPacketPositionCodec(handoff.pos().x, handoff.pos().y, handoff.pos().z);
        
        shiftEntityRotation(entity, deltaYaw, deltaPitch);
        
        // Keeps the original interpolation deadline.
        // Restarting it would pull a fast entity toward a stale target after the crossing.
        // An interpolation without steps left is cancelled instead of snapped, so the mapped previous-tick state is kept.
        // Its target can equal the current position while a living entity still has steps left.
        InterpolationHandler interpolation = entity.getInterpolation();
        if (remainingSteps > 0) {
            setInterpolationTarget(
                entity, handoff.transformPoint().apply(lerpTarget),
                lerpYaw + deltaYaw, lerpPitch + deltaPitch,
                remainingSteps
            );
        }
        else if (interpolation != null) {
            interpolation.cancel();
        }
        entity.lerpMotion(newVelocity);
    }
    
    /**
     * Adds the rotation the server applied during the teleport to the entity's current and previous rotations.
     */
    private static void shiftEntityRotation(Entity entity, float deltaYaw, float deltaPitch) {
        if (deltaYaw == 0 && deltaPitch == 0) return;
        
        entity.setYRot(entity.getYRot() + deltaYaw);
        entity.yRotO += deltaYaw;
        entity.setXRot(entity.getXRot() + deltaPitch);
        entity.xRotO += deltaPitch;
        if (entity instanceof LivingEntity livingEntity) {
            livingEntity.yHeadRot += deltaYaw;
            livingEntity.yHeadRotO += deltaYaw;
            livingEntity.yBodyRot += deltaYaw;
            livingEntity.yBodyRotO += deltaYaw;
            if (livingEntity instanceof IELivingEntityInterpolation headLerp && headLerp.ip_getLerpHeadSteps() > 0) {
                headLerp.ip_setLerpYHeadRot(headLerp.ip_getLerpYHeadRot() + deltaYaw);
            }
        }
    }
    
    public static class RemoteCallables {
        public static void prepareCrossDimensionEntityTeleport(
            ResourceKey<Level> sourceDimension, ResourceKey<Level> destinationDimension,
            int entityId, int portalId, UUID portalUuid, Vec3 sourceTarget, double serverSpeed
        ) {
            ClientLevel world = ClientWorldLoader.getWorld(sourceDimension);
            Entity entity = world.getEntity(entityId);
            Portal portal = findPortal(world, portalId, portalUuid);
            if (entity == null || portal == null) return;
            // The server also sends the call to the teleporting player, whose client has already teleported itself.
            if (entity instanceof LocalPlayer) return;
            
            boolean alreadyCrossed = hasCrossedPlane(portal, entity);
            if (!alreadyCrossed && !passesThroughPortal(entity, portal, sourceTarget)) return;
            
            PendingCrossDimensionEntityTeleport previous = pendingCrossDimensionEntityTeleports.get(entityId);
            if (previous != null) previous.finish();
            if (!alreadyCrossed && !(entity instanceof ItemEntity)) {
                setInterpolationTarget(
                    entity, getApproachTarget(entity, sourceTarget, serverSpeed),
                    entity.getYRot(), entity.getXRot(), INTERPOLATION_STEPS
                );
            }
            PendingCrossDimensionEntityTeleport pendingTeleport =
                new PendingCrossDimensionEntityTeleport(entity, portal, destinationDimension);
            DuplicateRemoval duplicate = findDuplicateRemoval(world, entityId);
            if (duplicate != null) {
                pendingTeleport.removalReceived = duplicate.removalReceived;
                pendingDuplicateRemovals.remove(duplicate);
            }
            pendingCrossDimensionEntityTeleports.put(entityId, pendingTeleport);
        }
        
        /**
         * Maps the interpolated client state of the entity through a same-dimension portal, preserving smooth motion.
         * Falls back to a plain position update when the mapped state is too far from the server position.
         */
        public static void updateEntityPosThroughPortal(
            ResourceKey<Level> dim, int entityId, int portalId, UUID portalUuid,
            Vec3 serverNewPos, float newYaw, float newPitch, float newHeadYaw,
            float oldYaw, float oldPitch, double serverSpeed
        ) {
            ClientLevel world = ClientWorldLoader.getWorld(dim);
            Entity entity = world.getEntity(entityId);
            if (entity == null) {
                Helper.err("cannot find entity to update position through portal");
                return;
            }
            // The server also sends the call to the teleporting player, whose client has already teleported itself.
            if (entity instanceof LocalPlayer) return;
            
            ArrayDeque<PendingEntityTeleport> queue = pendingEntityTeleports.get(entityId);
            
            Portal portal = findPortal(world, portalId, portalUuid);
            if (portal == null) {
                pendingEntityTeleports.remove(entityId);
                ClientTeleportationManager.RemoteCallables.updateEntityPos(
                    dim, entityId, serverNewPos, newYaw, newPitch, newHeadYaw
                );
                return;
            }
            
            if (queue != null && queue.size() >= MAX_QUEUED_HANDOFFS) {
                // The queued packets are relative to teleports that the snap replaces, so they are dropped.
                LOGGER.debug("Snapping entity that is too far behind: id={} clientPos={} serverPos={} queued={}",
                    entityId, entity.position(), serverNewPos, queue.size());
                pendingEntityTeleports.remove(entityId);
                Vec3 newVelocity = portal.getRotationD().rotate(entity.getDeltaMovement()).scale(portal.getScale());
                if (newVelocity.length() > MAX_HANDOFF_SPEED) {
                    newVelocity = newVelocity.normalize().scale(MAX_HANDOFF_SPEED);
                }
                // The server's body yaw is unknown, so the body keeps its offset from the head.
                float bodyYaw = entity instanceof LivingEntity living ?
                    newHeadYaw + Mth.wrapDegrees(living.yBodyRot - living.yHeadRot) : newYaw;
                ClientTeleportationManager.RemoteCallables.updateEntityPosWithBodyRotation(
                    dim, entityId, serverNewPos, newYaw, newPitch, newHeadYaw, bodyYaw
                );
                entity.lerpMotion(newVelocity);
                // The entity keeps moving until the next position packet arrives.
                setInterpolationTarget(
                    entity, serverNewPos.add(newVelocity.scale(INTERPOLATION_STEPS)),
                    newYaw, newPitch, INTERPOLATION_STEPS
                );
                return;
            }
            
            DQuaternion rotation = portal.getRotationD();
            Vec3 originPos = portal.getOriginPos();
            Vec3 destPos = portal.getDestPos();
            double scale = portal.getScale();
            ServerHandoff handoff = new ServerHandoff(
                serverNewPos, newYaw, newPitch, newHeadYaw, oldYaw, oldPitch, serverSpeed,
                p -> rotation.rotate(p.subtract(originPos)).scale(scale).add(destPos),
                v -> rotation.rotate(v).scale(scale)
            );
            
            Runnable apply = () -> applyEntityPosThroughPortal(dim, entityId, handoff);
            
            Vec3 sourceTarget = rotation.getConjugated()
                .rotate(serverNewPos.subtract(destPos).scale(1.0 / scale)).add(originPos);
            
            if (queue != null && !queue.isEmpty()) {
                // The entity is still short of an earlier portal, so this portal is reached after the earlier handoffs.
                // The source-side target is in the frame the entity is in after those handoffs, so it is used then.
                LOGGER.debug("Queueing entity portal handoff: id={} queued={}", entityId, queue.size());
                queue.addLast(new PendingEntityTeleport(entity, portal, apply, sourceTarget, serverSpeed));
                return;
            }
            
            if (!hasCrossedPlane(portal, entity) && passesThroughPortal(entity, portal, sourceTarget)) {
                setInterpolationTarget(
                    entity, getApproachTarget(entity, sourceTarget, serverSpeed),
                    entity.getYRot(), entity.getXRot(), INTERPOLATION_STEPS
                );
                LOGGER.debug("Delaying entity portal handoff: id={} sourcePos={} sourceTarget={} distance={}",
                    entityId, entity.position(), sourceTarget, portal.getDistanceToPlane(entity.getEyePosition()));
                ArrayDeque<PendingEntityTeleport> newQueue = new ArrayDeque<>();
                newQueue.addLast(new PendingEntityTeleport(entity, portal, apply, sourceTarget, serverSpeed));
                pendingEntityTeleports.put(entityId, newQueue);
                return;
            }
            apply.run();
        }
    }
}
