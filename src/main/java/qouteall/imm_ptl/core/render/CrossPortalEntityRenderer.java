package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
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
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.collision.PortalCollisionEntry;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.teleportation.ClientEntityPortalHandoff;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.Plane;

import java.util.WeakHashMap;

@Environment(EnvType.CLIENT)
public class CrossPortalEntityRenderer {
    private static final Minecraft client = Minecraft.getInstance();
    
    //there is no weak hash set
    private static final WeakHashMap<Entity, Object> collidedEntities = new WeakHashMap<>();
    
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
    
    /**
     * Transforms a point of the projected entity being rendered into the destination world.
     * Returns the point unchanged when no projection is being rendered.
     */
    public static Vec3 transformForProjection(Vec3 pos) {
        return projectionLightPortal == null ? pos : projectionLightPortal.transformPoint(pos);
    }
    
    /**
     * Draws the ground shadow of the projected entity being rendered onto the destination world.
     * The shadow is not rotated by the portal, so it always lies flat on the destination blocks.
     */
    public static void renderProjectionShadow(MultiBufferSource buffer, float weight, float partialTick, float size) {
        Portal portal = projectionLightPortal;
        Entity entity = projectionLightEntity;
        if (portal == null || entity == null) {
            return;
        }
        
        Vec3 sourcePos = new Vec3(
            Mth.lerp(partialTick, entity.xOld, entity.getX()),
            Mth.lerp(partialTick, entity.yOld, entity.getY()),
            Mth.lerp(partialTick, entity.zOld, entity.getZ())
        );
        
        ProjectedEntityShadow.render(
            projectionBaseModelView, client.gameRenderer.getMainCamera().getPosition(), buffer,
            ClientWorldLoader.getWorld(portal.getDestDim()),
            portal.transformPoint(sourcePos), weight, size, (float) portal.getScaling()
        );
    }
    
    // EMF shares animation LOD timers between an entity and its projection.
    public static boolean isRenderingPortalIntersectingEntity = false;
    
    public static void init() {
        IPGlobal.POST_CLIENT_TICK_EVENT.register(CrossPortalEntityRenderer::onClientTick);
        
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(CrossPortalEntityRenderer::cleanUp);
        
        ClientWorldLoader.CLIENT_DIMENSION_DYNAMIC_REMOVE_EVENT.register(dim -> cleanUp());
    }
    
    private static void cleanUp() {
        collidedEntities.clear();
    }
    
    private static void onClientTick() {
        collidedEntities.entrySet().removeIf(entry -> {
            Entity entity = entry.getKey();
            return entity.isRemoved() || !((IEEntity) entity).ip_isCollidingWithPortal();
        });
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
        
        renderEntityProjections(matrixStack);
    }
    
    public static void beforeRenderingEntity(Entity entity, PoseStack matrixStack) {
        isRenderingPortalIntersectingEntity = isCrossPortalRenderingEnabled() && collidedEntities.containsKey(entity);
        if (!isCrossPortalRenderingEnabled()) {
            return;
        }
        if (!PortalRendering.isRendering()) {
            if (collidedEntities.containsKey(entity)) {
                PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
                
                if (collisionHandler != null) {
                    for (PortalCollisionEntry e : collisionHandler.portalCollisions) {
                        Portal collidingPortal = e.portal;
                        
                        //draw already built triangles
                        client.renderBuffers().bufferSource().endBatch();
                        
                        FrontClipping.setupOuterClipping(matrixStack, collidingPortal);
                    }
                }
            }
        }
        else if (collidedEntities.containsKey(entity)) {
            // The portal view already uses the primary plane, so the outer clipping uses the secondary plane.
            PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
            
            if (collisionHandler != null) {
                for (PortalCollisionEntry e : collisionHandler.portalCollisions) {
                    // Draw the already built triangles without the secondary plane.
                    client.renderBuffers().bufferSource().endBatch();
                    
                    FrontClipping.setupSecondaryOuterClipping(matrixStack, e.portal);
                }
            }
        }
    }
    
    public static void afterRenderingEntity(Entity entity) {
        isRenderingPortalIntersectingEntity = false;
        if (!isCrossPortalRenderingEnabled()) {
            return;
        }
        if (!PortalRendering.isRendering()) {
            if (collidedEntities.containsKey(entity)) {
                //draw it with culling in a separate draw call
                client.renderBuffers().bufferSource().endBatch();
                FrontClipping.disableClipping();
            }
        }
        else if (FrontClipping.isSecondaryClippingEnabled) {
            // Draw the entity with the secondary plane before it is turned off.
            client.renderBuffers().bufferSource().endBatch();
            FrontClipping.disableSecondaryClipping();
        }
    }
    
    //if an entity is in overworld but halfway through a nether portal
    //then it has a projection in nether
    private static void renderEntityProjections(PoseStack matrixStack) {
        if (!isCrossPortalRenderingEnabled()) {
            return;
        }
        
        ResourceKey<Level> clientDim = client.level.dimension();
        
        for (Entity entity : collidedEntities.keySet()) {
            if (ClientEntityPortalHandoff.hideDestinationEntity(entity)) continue;
            PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
            
            if (collisionHandler != null) {
                for (PortalCollisionEntry e : collisionHandler.portalCollisions) {
                    Portal collidingPortal = e.portal;
                    if (!(collidingPortal instanceof Mirror)) {
                        ResourceKey<Level> projectionDimension = collidingPortal.getDestDim();
                        if (clientDim == projectionDimension) {
                            renderProjectedEntity(entity, collidingPortal, matrixStack);
                        }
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
        Matrix4f shadowModelView, @Nullable Frustum frustum, MultiBufferSource.BufferSource consumers
    ) {
        if (!isCrossPortalRenderingEnabled() || client.level == null || collidedEntities.isEmpty()) {
            return;
        }
        
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(shadowModelView);
        ResourceKey<Level> clientDim = client.level.dimension();
        
        for (Entity entity : collidedEntities.keySet()) {
            if (ClientEntityPortalHandoff.hideDestinationEntity(entity)) continue;
            PortalCollisionHandler collisionHandler = ((IEEntity) entity).ip_getPortalCollisionHandler();
            if (collisionHandler == null) continue;
            
            for (PortalCollisionEntry e : collisionHandler.portalCollisions) {
                Portal portal = e.portal;
                if (portal instanceof Mirror || portal.getDestDim() != clientDim) continue;
                
                if (frustum != null) {
                    AABB box = Helper.transformBox(getInterpolatedRenderBounds(entity), portal::transformPoint);
                    if (!frustum.isVisible(box)) continue;
                }
                
                // Flush the geometry that must not be clipped.
                consumers.endBatch();
                FrontClipping.setupInnerClipping(portal.getInnerClipping(), shadowModelView, 0);
                try {
                    renderEntity(entity, portal, poseStack, consumers, true);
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
                    Vec3 cameraPos = client.gameRenderer.getMainCamera().getPosition();
                    
                    Plane innerClipping = collidingPortal.getInnerClipping();
                    
                    boolean isHidden = innerClipping != null &&
                        !innerClipping.isPointOnPositiveSide(cameraPos);
                    if (renderingPortal == collidingPortal || !isHidden) {
                        renderEntity(entity, collidingPortal, matrixStack, client.renderBuffers().bufferSource(), false);
                    }
                }
            }
        }
        else {
            FrontClipping.disableClipping();
            // don't draw the existing triangles with culling enabled
            client.renderBuffers().bufferSource().endBatch();
            
            FrontClipping.setupInnerClipping(
                collidingPortal.getInnerClipping(), matrixStack.last().pose(), 0
            );
            renderEntity(entity, collidingPortal, matrixStack, client.renderBuffers().bufferSource(), false);
            FrontClipping.disableClipping();
        }
    }
    
    private static void renderEntity(
        Entity entity,
        Portal transformingPortal,
        PoseStack matrixStack,
        MultiBufferSource.BufferSource consumers,
        boolean isShadowMapPass
    ) {
        Vec3 cameraPos = client.gameRenderer.getMainCamera().getPosition();
        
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
                RenderStates.getPartialTick(), matrixStack,
                consumers
            );
            //immediately invoke draw call
            consumers.endBatch();
        }
        finally {
            matrixStack.popPose();
            isRenderingEntityProjection = false;
            projectionLightPortal = null;
            projectionLightEntity = null;
        }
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
            matrixStack.mulPose(portal.getRotation().toMcQuaternion());
        }
        
        matrixStack.translate(-anchor.x, -anchor.y, -anchor.z);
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
                        Vec3 cameraPos = PortalRenderer.client.gameRenderer.getMainCamera().getPosition();
                        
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
    
    private static AABB getInterpolatedRenderBounds(Entity entity) {
        // Entity rendering uses xOld/yOld/zOld, which can differ from xo/yo/zo outside normal ticks.
        double partialTick = RenderStates.getPartialTick();
        Vec3 pos = entity.position();
        
        return entity.getBoundingBoxForCulling().move(
            Mth.lerp(partialTick, entity.xOld, pos.x) - pos.x,
            Mth.lerp(partialTick, entity.yOld, pos.y) - pos.y,
            Mth.lerp(partialTick, entity.zOld, pos.z) - pos.z
        );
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
                .distanceTo(client.gameRenderer.getMainCamera().getPosition());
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
