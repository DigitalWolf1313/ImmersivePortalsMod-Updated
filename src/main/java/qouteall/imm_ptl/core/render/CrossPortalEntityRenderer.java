package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ScaleUtils;
import qouteall.imm_ptl.core.collision.CollisionHelper;
import qouteall.imm_ptl.core.collision.PortalCollisionEntry;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.teleportation.ClientEntityPortalHandoff;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.Plane;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.minecraft.client.renderer.SubmitNodeCollection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Set;
import java.util.WeakHashMap;

@Environment(EnvType.CLIENT)
public class CrossPortalEntityRenderer {
    private static final Minecraft client = Minecraft.getInstance();
    
    //there is no weak hash set
    private static final WeakHashMap<Entity, Object> collidedEntities = new WeakHashMap<>();
    
    // How far the rendered geometry of an entity may reach beyond its hitbox, in blocks.
    private static final double RENDER_REACH = 4.0;
    
    // The entities whose rendered geometry may reach a portal, with the portals that are near them.
    // It is rebuilt every tick.
    private static Map<Entity, List<Portal>> renderCandidates = new HashMap<>();
    
    // The geometry of a render candidate is measured at most once per frame.
    private static final WeakHashMap<Entity, RenderMeasurement> renderMeasurements = new WeakHashMap<>();
    
    private static class RenderMeasurement {
        int frameIndex = -1;
        
        // The bounds of the submitted geometry in world space. Null when nothing measurable was submitted.
        @Nullable
        AABB bounds;
        
        // The portals that the bounds reach.
        List<Portal> portals = List.of();
    }
    
    // The render state does not reference its entity, so the entities that may reach a portal are recorded at extraction.
    private static final WeakHashMap<EntityRenderState, Entity> candidateEntityStates = new WeakHashMap<>();
    
    // The model view matrix that the normally rendered entities are submitted with.
    private static final Matrix4f entityModelView = new Matrix4f();
    
    public static boolean isRenderingEntityNormally = false;
    
    public static boolean isRenderingEntityProjection = false;
    
    private static Portal projectionLightPortal;
    private static Entity projectionLightEntity;
    private static float projectionLightPartialTick;
    
    /**
     * The world and position that the light of a projected entity is read from.
     */
    public record ProjectionLightSample(Level level, BlockPos pos) {}
    
    /**
     * Returns where the light should be read for the projected entity being rendered.
     * Returns null when the light should be read normally.
     */
    @Nullable
    public static ProjectionLightSample getProjectionLightSample(Level level, BlockPos pos, Entity entity) {
        if (projectionLightPortal == null || level != projectionLightPortal.level()) {
            return null;
        }
        
        Vec3 probe = entity.getLightProbePosition(projectionLightPartialTick);
        Vec3 samplePos = entity == projectionLightEntity && BlockPos.containing(probe).equals(pos)
            ? probe : Vec3.atCenterOf(pos);
        BlockPos destinationPos = BlockPos.containing(projectionLightPortal.transformPoint(samplePos));
        return new ProjectionLightSample(ClientWorldLoader.getWorld(projectionLightPortal.getDestDim()), destinationPos);
    }
    
    // The model view matrix before the portal transformation is applied to the projection.
    private static final Matrix4f projectionBaseModelView = new Matrix4f();
    
    // The center of the projected shadow relative to the camera.
    @Nullable
    private static Vec3 projectionShadowPos;
    
    /**
     * Transforms a point of the projected entity being rendered into the destination world.
     * Returns the point unchanged when no projection is being rendered.
     */
    public static Vec3 transformForProjection(Vec3 pos) {
        return projectionLightPortal == null ? pos : projectionLightPortal.transformPoint(pos);
    }
    
    /**
     * Fills the shadow pieces of the projected entity being rendered from the destination world.
     * Leaves the pieces empty when no shadow should be drawn.
     * The size and the strength are the vanilla values of the entity's renderer.
     */
    public static void extractProjectionShadow(EntityRenderState state, float size, float strength) {
        state.shadowPieces.clear();
        state.shadowRadius = 0.0F;
        projectionShadowPos = null;
        
        Portal portal = projectionLightPortal;
        Entity entity = projectionLightEntity;
        if (portal == null || entity == null || size <= 0.0F) {
            return;
        }
        
        if (!client.options.entityShadows().get() || state.isInvisible) {
            return;
        }
        
        // The Iris shadow map has no circle shadows.
        if (IrisInterface.invoker.isRenderingShadowMap()) {
            return;
        }
        
        float partialTick = projectionLightPartialTick;
        Vec3 sourcePos = new Vec3(
            Mth.lerp(partialTick, entity.xOld, entity.getX()),
            Mth.lerp(partialTick, entity.yOld, entity.getY()),
            Mth.lerp(partialTick, entity.zOld, entity.getZ())
        );
        Vec3 destPos = portal.transformPoint(sourcePos);
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        
        // The shadow strength fades with distance, so it is measured from the destination position.
        float pow = (float) ((1.0 - cameraPos.distanceToSqr(destPos) / 256.0) * strength);
        if (pow <= 0.0F) {
            return;
        }
        
        float scaling = (float) portal.getScaling();
        ProjectedEntityShadow.extract(
            state.shadowPieces, ClientWorldLoader.getWorld(portal.getDestDim()),
            destPos, pow, size, scaling
        );
        state.shadowRadius = Math.min(size * scaling, 32.0F);
        projectionShadowPos = destPos.subtract(cameraPos);
    }
    
    /**
     * Creates the pose that the projected shadow is submitted with.
     * The shadow is not rotated by the portal, so it always lies flat on the destination blocks.
     * Returns null when the projected entity has no shadow.
     */
    @Nullable
    public static PoseStack createProjectionShadowPose() {
        Vec3 shadowPos = projectionShadowPos;
        if (projectionLightPortal == null || shadowPos == null) {
            return null;
        }
        
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(projectionBaseModelView).translate(
            (float) shadowPos.x, (float) shadowPos.y, (float) shadowPos.z
        );
        return poseStack;
    }
    
    // EMF shares animation LOD timers between an entity and its projection.
    public static boolean isRenderingPortalIntersectingEntity = false;
    
    public static void init() {
        IPGlobal.POST_CLIENT_TICK_EVENT.register(CrossPortalEntityRenderer::onClientTick);
        
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(CrossPortalEntityRenderer::cleanUp);
        
        ClientWorldLoader.CLIENT_DIMENSION_DYNAMIC_REMOVE_EVENT.register(dim -> cleanUp());
    }
    
    private static final double MAX_SECTION_SEARCH_SIZE = 512;
    
    private static void cleanUp() {
        collidedEntities.clear();
        candidateEntityStates.clear();
        deferredBatches.clear();
        renderCandidates = new HashMap<>();
        renderMeasurements.clear();
    }
    
    private static void onClientTick() {
        collidedEntities.entrySet().removeIf(entry -> {
            Entity entity = entry.getKey();
            return entity.isRemoved() || !((IEEntity) entity).ip_isCollidingWithPortal();
        });
        
        updateRenderCandidates();
    }
    
    /**
     * Finds the entities that are close enough to a portal for their rendered geometry to reach it.
     * Their geometry is measured at render time, because the hitbox does not include things like held items.
     */
    private static void updateRenderCandidates() {
        Map<Entity, List<Portal>> newCandidates = new HashMap<>();
        
        if (isCrossPortalRenderingEnabled() && ClientWorldLoader.getIsInitialized()) {
            for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                List<Portal> portals = new ArrayList<>(GlobalPortalStorage.getGlobalPortals(world));
                for (Entity entity : McHelper.getWorldEntityList(world)) {
                    if (entity instanceof Portal portal) {
                        portals.add(portal);
                    }
                }
                
                for (Portal portal : portals) {
                    collectRenderCandidates(world, portal, newCandidates);
                }
            }
        }
        
        renderCandidates = newCandidates;
        renderMeasurements.keySet().retainAll(newCandidates.keySet());
    }
    
    private static void collectRenderCandidates(ClientLevel world, Portal portal, Map<Entity, List<Portal>> output) {
        AABB portalBox = portal.getBoundingBox();
        
        Consumer<Entity> collector = entity -> {
            if (isRenderCandidate(entity, portal)) {
                output.computeIfAbsent(entity, e -> new ArrayList<>(2)).add(portal);
            }
        };
        
        // Global portals can span the whole world, which is too large for a search by sections.
        if (Math.max(portalBox.getXsize(), portalBox.getZsize()) > MAX_SECTION_SEARCH_SIZE) {
            McHelper.getWorldEntityList(world).forEach(collector);
        }
        else {
            McHelper.foreachEntitiesByBoxApproximateRegions(
                Entity.class, world, portalBox.inflate(RENDER_REACH), 8, collector
            );
        }
    }
    
    private static boolean isRenderCandidate(Entity entity, Portal portal) {
        if (entity instanceof Portal || entity.isRemoved() || !portal.canCollideWithEntity(entity)) {
            return false;
        }
        
        return entity.getBoundingBox().inflate(getRenderReach(entity)).intersects(portal.getBoundingBox());
    }
    
    private static double getRenderReach(Entity entity) {
        return RENDER_REACH * Math.max(1.0, ScaleUtils.getScale(entity));
    }
    
    /**
     * Drops the render data that describes the place an entity was moved away from.
     * The portals near the new place become render candidates immediately instead of at the next tick.
     */
    public static void onEntityMoved(Entity entity) {
        renderMeasurements.remove(entity);
        
        if (!isCrossPortalRenderingEnabled() || !(entity.level() instanceof ClientLevel world)) {
            renderCandidates.remove(entity);
            return;
        }
        
        List<Portal> portals = new ArrayList<>(2);
        for (Portal portal : GlobalPortalStorage.getGlobalPortals(world)) {
            if (isRenderCandidate(entity, portal)) {
                portals.add(portal);
            }
        }
        
        AABB searchBox = entity.getBoundingBox().inflate(getRenderReach(entity));
        portals.addAll(McHelper.findEntitiesByBox(
            Portal.class, world, searchBox, IPGlobal.maxNormalPortalRadius,
            portal -> !portals.contains(portal) && isRenderCandidate(entity, portal)
        ));
        
        if (portals.isEmpty()) {
            renderCandidates.remove(entity);
        }
        else {
            renderCandidates.put(entity, portals);
        }
    }
    
    public static void onEntityTickClient(Entity entity) {
        if (entity instanceof Portal) {
            return;
        }
        
        if (((IEEntity) entity).ip_isCollidingWithPortal()) {
            collidedEntities.put(entity, null);
        }
    }
    
    public static void onBeginRenderingEntitiesAndBlockEntities(Matrix4f modelView) {
        isRenderingEntityNormally = true;
        entityModelView.set(modelView);
        
        if (PortalRendering.isRendering()) {
            FrontClipping.setupInnerClipping(
                PortalRendering.getActiveClippingPlane(),
                modelView, 0
            );
        }
    }
    
    private static boolean isCrossPortalRenderingEnabled() {
        return IPGlobal.correctCrossPortalEntityRendering;
    }
    
    public static void onEndRenderingEntitiesAndBlockEntities(PoseStack matrixStack) {
        isRenderingEntityNormally = false;
        
        FrontClipping.disableClipping();
        
        if (!isCrossPortalRenderingEnabled()) {
            return;
        }
        
        if (!PortalRendering.isRendering() && projectionsDrawnEarly) {
            projectionsDrawnEarly = false;
        }
        else {
            renderEntityProjections(matrixStack);
        }
    }
    
    // The depth buffer is changed by the improved transparency composite, which breaks the later draws of flat shadows.
    // So with improved transparency the projections are drawn before it, with the other opaque draws.
    private static boolean projectionsDrawnEarly = false;
    
    /**
     * Draws the projections of the main view before the improved transparency pass.
     * The end of the entity draws then skips them.
     */
    public static void renderProjectionsEarly(PoseStack matrixStack) {
        if (!isCrossPortalRenderingEnabled() || PortalRendering.isRendering()) {
            return;
        }
        
        projectionsDrawnEarly = true;
        renderEntityProjections(matrixStack);
    }
    
    /**
     * Records the entity that an extracted render state belongs to.
     * Only the entities that may intersect a portal are recorded.
     */
    public static void onEntityExtracted(Entity entity, EntityRenderState state) {
        if (collidedEntities.containsKey(entity) || renderCandidates.containsKey(entity)) {
            candidateEntityStates.put(state, entity);
        }
    }
    
    public static void beforeSubmittingEntity(EntityRenderState state) {
        Entity entity = candidateEntityStates.get(state);
        isRenderingPortalIntersectingEntity = isCrossPortalRenderingEnabled()
            && entity != null
            && !getProjectionPortals(entity).isEmpty();
    }
    
    public static void afterSubmittingEntity() {
        isRenderingPortalIntersectingEntity = false;
    }
    
    /**
     * Returns the portal whose outer clipping plane must clip the entity of the render state.
     * Returns null when the entity is drawn without clipping.
     * While a portal is being rendered, the portal view's own plane stays active, so this plane is the secondary one.
     * The entity is drawn in its own batch when this returns a portal, because one clipping plane applies to a whole batch.
     */
    @Nullable
    public static Portal getOuterClippingPortal(EntityRenderState state) {
        if (!isCrossPortalRenderingEnabled()) {
            return null;
        }
        
        Entity entity = candidateEntityStates.get(state);
        if (entity == null) {
            return null;
        }
        
        AABB bounds = getInterpolatedRenderBounds(entity);
        Plane viewPlane = PortalRendering.isRendering() ? PortalRendering.getActiveClippingPlane() : null;
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        
        Portal result = null;
        boolean resultFacesCamera = false;
        boolean waitingForHandoff = ClientEntityPortalHandoff.getPendingHandoffPortal(entity) != null;
        for (Portal portal : getProjectionPortals(entity)) {
            Plane plane = portal.getPortalShape().getOuterClipping(portal.getThisSideState());
            if (plane == null) {
                continue;
            }
            
            // A plane that has the whole entity behind it would hide the entity.
            // A plane that has the whole entity in front of it clips nothing and would take the batch's only plane.
            // The reverse portal of the portal that the entity is leaving is such a plane.
            if (CollisionHelper.isBoxFullyBehindPlane(plane.pos(), plane.normal(), bounds)
                || CollisionHelper.isBoxFullyBehindPlane(plane.pos(), plane.normal().scale(-1), bounds)
            ) {
                continue;
            }
            
            // The portal view's own plane already clips the entity the same way as a plane that faces the same way.
            // A coplanar plane that faces the other way hides the part that the outer clipping removes,
            // so it is kept, except while the entity waits for its handoff.
            // The entity is then already past the plane, and keeping that plane would hide all of it.
            if (viewPlane != null && isCoplanar(plane, viewPlane)) {
                boolean sameFacing = plane.normal().dot(viewPlane.normal()) > 0;
                if (sameFacing || waitingForHandoff) {
                    continue;
                }
            }
            
            // Portals of the same plane but opposite facing can both be listed.
            // The one that faces the camera is chosen, so the choice does not depend on the list order.
            boolean facesCamera = plane.isPointOnPositiveSide(cameraPos);
            if (result == null || (facesCamera && !resultFacesCamera)) {
                result = portal;
                resultFacesCamera = facesCamera;
            }
        }
        return result;
    }
    
    private static boolean isCoplanar(Plane a, Plane b) {
        Vec3 normalA = a.normal().normalize();
        Vec3 normalB = b.normal().normalize();
        return Math.abs(Math.abs(normalA.dot(normalB)) - 1.0) < 1.0E-4
            && Math.abs(a.pos().subtract(b.pos()).dot(normalA)) < 0.05;
    }
    
    /**
     * The submitted nodes of an entity that intersects a portal, with the portal whose outer plane clips them.
     */
    public record DeferredBatch(Portal portal, Int2ObjectAVLTreeMap<SubmitNodeCollection> submits) {}
    
    // The entities are submitted before the main render target is cleared, so their draws wait for the main pass.
    private static final ArrayList<DeferredBatch> deferredBatches = new ArrayList<>();
    
    public static void deferBatch(Portal portal, Int2ObjectAVLTreeMap<SubmitNodeCollection> submits) {
        deferredBatches.add(new DeferredBatch(portal, submits));
    }
    
    /**
     * Returns the deferred batches and forgets them.
     */
    public static List<DeferredBatch> takeDeferredBatches() {
        if (deferredBatches.isEmpty()) {
            return List.of();
        }
        List<DeferredBatch> result = new ArrayList<>(deferredBatches);
        deferredBatches.clear();
        return result;
    }
    
    /**
     * Returns the portals that the entity is projected through.
     * These are the portals that its hitbox collides with and the portals that its rendered geometry reaches.
     */
    private static List<Portal> getProjectionPortals(Entity entity) {
        List<Portal> geometryPortals = measureRenderBounds(entity).portals;
        
        PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
        if (collisionHandler == null || collisionHandler.portalCollisions.isEmpty()) {
            return geometryPortals;
        }
        
        AABB bounds = getInterpolatedRenderBounds(entity);
        
        List<Portal> result = new ArrayList<>(geometryPortals);
        for (PortalCollisionEntry e : collisionHandler.portalCollisions) {
            if (!result.contains(e.portal) && !isProjectionFullyClipped(e.portal, bounds)
                && !isStaleCollision(entity, e.portal)
            ) {
                result.add(e.portal);
            }
        }
        return result;
    }
    
    /**
     * Returns whether the collision entry is for a portal that the entity is behind.
     * A teleported entity keeps such an entry for the flipped portal of its exit for a few ticks.
     * Players are excluded, because their camera teleports them, so their eye can be behind a portal that they use.
     * An entity that waits for its handoff is behind the portal that it is passing through.
     */
    private static boolean isStaleCollision(Entity entity, Portal portal) {
        if (entity instanceof Player || portal == ClientEntityPortalHandoff.getPendingHandoffPortal(entity)) {
            return false;
        }
        
        Plane plane = portal.getPortalShape().getOuterClipping(portal.getThisSideState());
        return plane != null && !plane.isPointOnPositiveSide(entity.getEyePosition());
    }
    
    /**
     * Returns whether the inner clipping of the portal removes the whole box.
     * A collision entry can outlive the entity's move away from the portal, and its projection would be a ghost.
     */
    private static boolean isProjectionFullyClipped(Portal portal, AABB bounds) {
        Plane innerClipping = portal.getInnerClipping();
        return innerClipping != null
            && CollisionHelper.isBoxFullyBehindPlane(innerClipping.pos(), innerClipping.normal(), bounds);
    }
    
    /**
     * Measures the geometry that the entity submits, at most once per frame.
     * The result has no portals when the entity is not a render candidate.
     */
    private static RenderMeasurement measureRenderBounds(Entity entity) {
        List<Portal> nearbyPortals = renderCandidates.get(entity);
        if (nearbyPortals == null) {
            return NO_MEASUREMENT;
        }
        
        RenderMeasurement measurement = renderMeasurements.computeIfAbsent(entity, e -> new RenderMeasurement());
        if (measurement.frameIndex == RenderStates.frameIndex) {
            return measurement;
        }
        measurement.frameIndex = RenderStates.frameIndex;
        
        float partialTick = RenderStates.getPartialTick();
        
        // The animation LOD of EMF must not skip the posing that the measurement needs.
        boolean oldIsRendering = isRenderingPortalIntersectingEntity;
        isRenderingPortalIntersectingEntity = true;
        try {
            measurement.bounds = ((IEWorldRenderer) client.levelRenderer).ip_measureEntityBounds(entity, partialTick);
        }
        finally {
            isRenderingPortalIntersectingEntity = oldIsRendering;
        }
        
        AABB bounds = measurement.bounds;
        if (bounds == null) {
            measurement.portals = List.of();
        }
        else {
            // The side of a portal that the entity is on is decided by its tick position, as teleportation is.
            // The interpolated position trails behind an exit portal right after a teleport,
            // which would pick the flipped portal, whose clipping hides the whole entity in the portal view.
            Vec3 eyePos = entity.getEyePosition();
            List<Portal> portals = new ArrayList<>(2);
            for (Portal portal : nearbyPortals) {
                if (bounds.intersects(portal.getBoundingBox()) &&
                    CollisionHelper.mayEntityCollideWithPortal(entity, portal, eyePos, bounds)
                ) {
                    portals.add(portal);
                }
            }
            measurement.portals = portals.isEmpty() ? List.of() : portals;
        }
        
        return measurement;
    }
    
    private static final RenderMeasurement NO_MEASUREMENT = new RenderMeasurement();
    
    /**
     * Returns the entities that may need a projection.
     */
    private static Collection<Entity> getProjectableEntities() {
        if (renderCandidates.isEmpty()) {
            return collidedEntities.keySet();
        }
        
        Set<Entity> result = new LinkedHashSet<>(collidedEntities.keySet());
        result.addAll(renderCandidates.keySet());
        return result;
    }
    
    /**
     * Sets up the outer clipping of the portal for the entity batch that is about to be drawn.
     * The portal view keeps its own plane on the primary slot, so the outer plane goes to the secondary slot.
     */
    public static void setupOuterClipping(Portal portal) {
        isOuterClippingSecondary = PortalRendering.isRendering() && FrontClipping.isClippingEnabled;
        if (isOuterClippingSecondary) {
            FrontClipping.setupSecondaryOuterClipping(portal);
        }
        else {
            FrontClipping.setupOuterClipping(entityModelView, portal);
        }
    }
    
    // Whether the batch that is being drawn uses the secondary slot for its outer plane.
    private static boolean isOuterClippingSecondary = false;
    
    /**
     * Turns off the clipping that {@link #setupOuterClipping} turned on.
     * Only the secondary plane is turned off when it was used, because the primary plane then belongs to the portal view.
     */
    public static void clearOuterClipping() {
        if (isOuterClippingSecondary) {
            FrontClipping.disableSecondaryClipping();
        }
        else {
            FrontClipping.disableClipping();
        }
        isOuterClippingSecondary = false;
    }
    
    //if an entity is in overworld but halfway through a nether portal
    //then it has a projection in nether
    private static void renderEntityProjections(PoseStack matrixStack) {
        if (!isCrossPortalRenderingEnabled()) {
            return;
        }
        
        ResourceKey<Level> clientDim = client.level.dimension();
        
        for (Entity entity : getProjectableEntities()) {
            if (ClientEntityPortalHandoff.hideDestinationEntity(entity)) continue;
            
            for (Portal collidingPortal : getProjectionPortals(entity)) {
                if (!(collidingPortal instanceof Mirror)) {
                    ResourceKey<Level> projectionDimension = collidingPortal.getDestDim();
                    if (clientDim == projectionDimension) {
                        renderProjectedEntity(entity, collidingPortal, matrixStack);
                    }
                }
            }
        }
    }
    
    /**
     * Renders the projections of portal-intersecting entities into the Iris shadow map.
     * The shadow view matrix is camera relative, so the clipping planes work the same as in the main pass.
     */
    public static void renderProjectionsInIrisShadowPass(
        Matrix4f shadowModelView, @Nullable Frustum frustum
    ) {
        if (!isCrossPortalRenderingEnabled() || client.level == null
            || (collidedEntities.isEmpty() && renderCandidates.isEmpty())
        ) {
            return;
        }
        
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(shadowModelView);
        ResourceKey<Level> clientDim = client.level.dimension();
        
        for (Entity entity : getProjectableEntities()) {
            if (ClientEntityPortalHandoff.hideDestinationEntity(entity)) continue;
            
            for (Portal portal : getProjectionPortals(entity)) {
                if (portal instanceof Mirror || portal.getDestDim() != clientDim) continue;
                
                if (frustum != null) {
                    AABB box = Helper.transformBox(getInterpolatedRenderBounds(entity), portal::transformPoint);
                    if (!frustum.isVisible(box)) continue;
                }
                
                FrontClipping.setupInnerClipping(portal.getInnerClipping(), shadowModelView, 0);
                try {
                    renderEntity(entity, portal, poseStack, true);
                    
                }
                finally {
                    FrontClipping.disableClipping();
                }
            }
        }
    }
    
    public static boolean hasIntersection(
        Vec3 outerPlanePos, Vec3 outerPlaneNormal,
        Vec3 entityPos, Vec3 collidingPortalNormal
    ) {
        return entityPos.subtract(outerPlanePos).dot(outerPlaneNormal) > 0.01 &&
            outerPlanePos.subtract(entityPos).dot(collidingPortalNormal) > 0.01;
    }
    
    private static void renderProjectedEntity(
        Entity entity,
        Portal collidingPortal,
        PoseStack matrixStack
    ) {
        if (PortalRendering.isRendering()) {
            Portal renderingPortal = PortalRendering.getRenderingPortal();
            //correctly rendering it needs two culling planes
            //use some rough check to work around
            
            if (renderingPortal instanceof Portal) {
                if (!Portal.isFlippedPortal(((Portal) renderingPortal), collidingPortal)
                    && !Portal.isReversePortal(((Portal) renderingPortal), collidingPortal)
                ) {
                    Vec3 cameraPos = client.gameRenderer.mainCamera().position();
                    
                    Plane innerClipping = collidingPortal.getInnerClipping();
                    
                    boolean isHidden = innerClipping != null &&
                        !innerClipping.isPointOnPositiveSide(cameraPos);
                    if (renderingPortal == collidingPortal || !isHidden) {
                        renderEntity(entity, collidingPortal, matrixStack, false);
                    }
                }
            }
        }
        else {
            FrontClipping.disableClipping();
            FrontClipping.setupInnerClipping(
                collidingPortal.getInnerClipping(), entityModelView, 0
            );
            renderEntity(entity, collidingPortal, matrixStack, false);
            FrontClipping.disableClipping();
        }
    }
    
    private static void renderEntity(
        Entity entity,
        Portal transformingPortal,
        PoseStack matrixStack,
        boolean isShadowMapPass
    ) {
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        
        ClientLevel newWorld = ClientWorldLoader.getWorld(transformingPortal.getDestDim());
        
        Vec3 entityPos = entity.position();
        Vec3 entityEyePos = McHelper.getEyePos(entity);
        Vec3 entityLastTickPos = new Vec3(entity.xOld, entity.yOld, entity.zOld);
        Vec3 entityLastTickEyePos = McHelper.getLastTickEyePos(entity);
        Level oldWorld = entity.level();
        
        Vec3 newEyePos = transformingPortal.transformPoint(entityEyePos);
        
        if (PortalRendering.isRendering() && !isShadowMapPass) {
            Portal renderingPortal = PortalRendering.getRenderingPortal();
            
            // Portal visibility must use the same interpolated pose as entity rendering.
            AABB transformedBoundingBox = Helper.transformBox(
                getInterpolatedRenderBounds(entity), transformingPortal::transformPoint
            );
            
            boolean intersects = PortalManipulation.isOtherSideBoxInside(transformedBoundingBox, renderingPortal);
            
            if (!intersects) {
                return;
            }
        }
        
        if (entity instanceof LocalPlayer) {
            if (!IPGlobal.renderYourselfInPortal) {
                return;
            }
            
            if (!transformingPortal.getDoRenderPlayer()) {
                return;
            }
            
            if (!isShadowMapPass && client.options.getCameraType().isFirstPerson()) {
                //avoid rendering player too near and block view
                double dis = newEyePos.distanceTo(cameraPos);
                double valve = 0.5 + entityLastTickPos.distanceTo(entityPos);
                if (transformingPortal.getScaling() > 1) {
                    valve *= transformingPortal.getScaling();
                }
                if (dis < valve) {
                    return;
                }
                
                AABB transformedBoundingBox =
                    Helper.transformBox(RenderStates.originalPlayerBoundingBox, transformingPortal::transformPoint);
                if (transformedBoundingBox.contains(CHelper.getCurrentCameraPos())) {
                    return;
                }
            }
        }
        
        isRenderingEntityProjection = true;
        projectionBaseModelView.set(matrixStack.last().pose());
        projectionLightPortal = transformingPortal;
        projectionLightEntity = entity;
        projectionLightPartialTick = RenderStates.getPartialTick();
        matrixStack.pushPose();
        try {
            // we don't switch the entity position now
            // to make the entity to render in the new position,
            // we change the camera pos passed in
            
            // renderedPos = entityPos - cameraPos
            // cameraPos = entityPos - renderedPos
            
            // expectedRenderedPos = newEntityPos - cameraPos
            // newCameraPos = entityPos - expectedRenderedPos
            //              = entityPos - newEntityPos + cameraPos
            
            Vec3 entityInstantPos = entityLastTickPos.lerp(entityPos, RenderStates.getPartialTick());
            Vec3 newEntityInstantPos = transformingPortal.transformPoint(entityInstantPos);
            Vec3 newCameraPos = entityInstantPos.subtract(newEntityInstantPos).add(cameraPos);
            
            setupEntityProjectionRenderingTransformation(
                transformingPortal, matrixStack,
                entityPos, entityLastTickPos,
                newCameraPos
            );
            
            ((IEWorldRenderer) client.levelRenderer).ip_myRenderEntity(
                entity,
                newCameraPos.x, newCameraPos.y, newCameraPos.z,
                RenderStates.getPartialTick(), matrixStack
            );
        }
        finally {
            matrixStack.popPose();
            isRenderingEntityProjection = false;
            projectionLightPortal = null;
            projectionLightEntity = null;
            projectionShadowPos = null;
        }
    }
    
    /**
     * Returns the flame yaw that faces the camera after portal transformations.
     * Vanilla only uses the camera rotation, which misses portal rotations and mirrors.
     */
    public static Quaternionf getFlameRotation(
        Quaternionf vanillaRotation, Matrix4f viewRotation, PoseStack poseStack
    ) {
        if (!hasBillboardTransformation()) {
            return vanillaRotation;
        }
        
        Matrix3f viewToEntity = getEntityToView(viewRotation, poseStack).invert();
        Vector3f back = viewToEntity.transform(new Vector3f(0, 0, 1)).normalize();
        Vector3f up = viewToEntity.transform(new Vector3f(0, 1, 0)).normalize();
        
        // The up vector keeps the yaw defined when the camera looks straight up or down.
        float x = back.x - up.x * back.y;
        float z = back.z - up.z * back.y;
        return new Quaternionf().rotationY((float) Math.atan2(x, z));
    }
    
    /**
     * Returns the transformation that turns a billboard upright and readable towards the camera, keeping its size.
     * Returns null when the vanilla camera orientation is already correct.
     * In mirrors it contains a reflection, which relies on face culling being disabled there.
     */
    @Nullable
    public static Matrix4f getBillboardTransformation(Matrix4f viewRotation, PoseStack poseStack) {
        if (!hasBillboardTransformation()) {
            return null;
        }
        
        Matrix3f entityToView = getEntityToView(viewRotation, poseStack);
        float scale = (float) Math.cbrt(Math.abs(entityToView.determinant()));
        return new Matrix4f(entityToView.invert().scale(scale));
    }
    
    // Other renders, such as entities in screens, keep the vanilla orientation.
    private static boolean hasBillboardTransformation() {
        return isRenderingEntityProjection
            || WorldRenderInfo.isRendering()
            || TransformationManager.isAnimationRunning();
    }
    
    private static Matrix3f getEntityToView(Matrix4f viewRotation, PoseStack poseStack) {
        Matrix3f entityToView = viewRotation.get3x3(new Matrix3f());
        if (isRenderingEntityProjection) {
            // The projection's pose contains the portal transformation on top of the base pose.
            entityToView
                .mul(projectionBaseModelView.get3x3(new Matrix3f()).invert())
                .mul(poseStack.last().pose().get3x3(new Matrix3f()));
        }
        return entityToView;
    }
    
    private static void setupEntityProjectionRenderingTransformation(
        Portal portal, PoseStack matrixStack,
        Vec3 entityPos, Vec3 entityLastTickPos, Vec3 cameraPos
    ) {
        if (portal.getScaling() == 1.0 && portal.getRotation() == null) {
            return;
        }
        
        Vec3 anchor = entityLastTickPos.lerp(entityPos, RenderStates.getPartialTick())
            .subtract(cameraPos);
        
        matrixStack.translate(anchor.x, anchor.y, anchor.z);
        
        float scaling = (float) portal.getScaling();
        matrixStack.scale(scaling, scaling, scaling);
        
        if (portal.getRotation() != null) {
            matrixStack.rotate(portal.getRotation().toMcQuaternion());
        }
        
        matrixStack.translate(-anchor.x, -anchor.y, -anchor.z);
    }
    
    /**
     * Returns the culling box moved to the position that the entity is drawn at.
     * Returns null when the entity is drawn at the position of the given box.
     * The box is not moved for an entity that has just been added, because its previous position is not set yet.
     */
    @Nullable
    public static AABB getCullingBoxAtRenderPos(Entity entity, AABB cullingBox) {
        if (entity.tickCount == 0) {
            return null;
        }
        
        double partialTick = RenderStates.getPartialTick();
        double dx = Mth.lerp(partialTick, entity.xOld, entity.getX()) - entity.getX();
        double dy = Mth.lerp(partialTick, entity.yOld, entity.getY()) - entity.getY();
        double dz = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - entity.getZ();
        
        double distanceSqr = dx * dx + dy * dy + dz * dz;
        if (distanceSqr < 1.0E-6 || distanceSqr > 64.0 * 64.0) {
            return null;
        }
        
        return cullingBox.move(dx, dy, dz);
    }
    
    public static boolean shouldRenderPlayerDefault() {
        if (!IPGlobal.renderYourselfInPortal) {
            return false;
        }
        if (!WorldRenderInfo.isRendering()) {
            return false;
        }
        LocalPlayer player = client.player;
        assert player != null;
        
        if (PortalRendering.isRendering()) {
            Portal renderingPortal = PortalRendering.getRenderingPortal();
            if (renderingPortal instanceof Mirror) {
                // if the camera pos is too close to the mirror,
                // it will show the inside of the player head.
                // avoid rendering player in this case.
                float width = player.getBbWidth();
                if (renderingPortal.getDistanceToNearestPointInPortal(player.getEyePosition()) < width * 0.8) {
                    return false;
                }
            }
        }
        
        if (client.level == player.level()) {
            return true;
        }
        
        return false;
    }
    
    public static boolean shouldRenderEntityNow(Entity entity) {
        Validate.notNull(entity);
        if (ClientEntityPortalHandoff.hideDestinationEntity(entity)) return false;
        if (IrisInterface.invoker.isRenderingShadowMap()) {
            return true;
        }
        if (PortalRendering.isRendering()) {
            Portal renderingPortal = PortalRendering.getRenderingPortal();
            Portal collidingPortal = ((IEEntity) entity).ip_getCollidingPortal();
            
            if (entity instanceof Player && !renderingPortal.getDoRenderPlayer()) {
                return false;
            }
            
            if (collidingPortal != null && !(entity instanceof LocalPlayer)) {
                if (renderingPortal instanceof Portal) {
                    if (!Portal.isReversePortal(collidingPortal, ((Portal) renderingPortal))) {
                        Vec3 cameraPos = PortalRenderer.client.gameRenderer.mainCamera().position();
                        
                        boolean isHidden = cameraPos.subtract(collidingPortal.getOriginPos())
                            .dot(collidingPortal.getNormal()) < 0;
                        if (isHidden) {
                            return false;
                        }
                    }
                }
            }
            
            // The body can cross the destination plane before the interpolated eye does.
            // GPU clipping removes the portion outside the destination side.
            return entity instanceof LocalPlayer
                ? renderingPortal.isOnDestinationSide(getRenderingCameraPos(entity), -0.01)
                : PortalManipulation.isOtherSideBoxInside(getInterpolatedRenderBounds(entity), renderingPortal);
        }
        return true;
    }
    
    /**
     * Returns the hitbox at the rendered position, extended by the measured geometry when there is a recent one.
     * Measuring here would submit an entity in the middle of the extraction, so only an existing measurement is used.
     */
    private static AABB getInterpolatedRenderBounds(Entity entity) {
        // Entity rendering uses xOld/yOld/zOld, which can differ from xo/yo/zo outside normal ticks.
        double partialTick = RenderStates.getPartialTick();
        Vec3 pos = entity.position();
        
        AABB hitbox = entity.getBoundingBox().move(
            Mth.lerp(partialTick, entity.xOld, pos.x) - pos.x,
            Mth.lerp(partialTick, entity.yOld, pos.y) - pos.y,
            Mth.lerp(partialTick, entity.zOld, pos.z) - pos.z
        );
        
        RenderMeasurement measurement = renderMeasurements.get(entity);
        if (measurement != null && measurement.bounds != null
            && RenderStates.frameIndex - measurement.frameIndex <= 1
            && measurement.bounds.intersects(hitbox.inflate(getRenderReach(entity)))
        ) {
            return hitbox.minmax(measurement.bounds);
        }
        return hitbox;
    }
    
    public static boolean shouldRenderPlayerNormally(Entity entity) {
        if (!client.options.getCameraType().isFirstPerson()) {
            return true;
        }
        
        if (RenderStates.originalPlayerBoundingBox.contains(CHelper.getCurrentCameraPos())) {
            return false;
        }
        
        double distanceToCamera =
            getRenderingCameraPos(entity)
                .distanceTo(client.gameRenderer.mainCamera().position());
        //avoid rendering player too near and block view except mirror
        return distanceToCamera > 1 || PortalRendering.isRenderingOddNumberOfMirrors();
    }
    
    public static Vec3 getRenderingCameraPos(Entity entity) {
        if (entity instanceof LocalPlayer) {
            return RenderStates.originalPlayerPos.add(
                McHelper.getEyeOffset(entity)
            );
        }
        return entity.getEyePosition(RenderStates.getPartialTick());
    }
}
