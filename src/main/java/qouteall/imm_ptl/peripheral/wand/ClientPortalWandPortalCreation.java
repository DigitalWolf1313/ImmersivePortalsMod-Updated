package qouteall.imm_ptl.peripheral.wand;

import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.mc_utils.WireRenderingHelper;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalUtils;
import qouteall.imm_ptl.core.portal.animation.TimingFunction;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.CustomTextOverlay;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.api.McRemoteProcedureCall;
import qouteall.q_misc_util.my_util.Circle;
import qouteall.q_misc_util.my_util.Plane;
import qouteall.q_misc_util.my_util.RayTraceResult;
import qouteall.q_misc_util.my_util.WithDim;
import qouteall.q_misc_util.my_util.animation.Animated;
import qouteall.q_misc_util.my_util.animation.RenderedPlane;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The process and relevant marking rendering is handled purely on client side.
 * When it finishes, it performs a remote procedure call to create the portal.
 */
@Environment(EnvType.CLIENT)
public class ClientPortalWandPortalCreation {
    
    private static final Logger LOGGER = LogUtils.getLogger();
    
    public static final Animated<Vec3> cursor = new Animated<>(
        Animated.VEC3_NULLABLE_TYPE_INFO,
        () -> RenderStates.renderStartNanoTime,
        TimingFunction.sine::mapProgress,
        null
    );
    
    public static final Animated<RenderedPlane> renderedPlane = new Animated<>(
        Animated.RENDERED_PLANE_TYPE_INFO,
        () -> RenderStates.renderStartNanoTime,
        TimingFunction.sine::mapProgress,
        RenderedPlane.NONE
    );
    
    /**
     * The dimension of the cursor.
     * It differs from the player's dimension when the cursor is pointing through portals.
     */
    @Nullable
    private static ResourceKey<Level> cursorDimension = null;
    
    /**
     * The portals that the view ray passed through to reach the cursor, in order.
     * It is used to carry the cursor animation across portals.
     */
    private static List<Portal> cursorPortalChain = List.of();
    
    // The teleportation time that the cursor animation has accounted for.
    private static long lastSeenTeleportTime = -1;
    
    // The dimension of the player when the portal chain was recorded.
    @Nullable
    private static ResourceKey<Level> cursorChainOriginDimension = null;
    
    // the proto-portal determined by placed anchors
    @NotNull
    public static ProtoPortal protoPortal = new ProtoPortal();
    
    public static void reset() {
        protoPortal = new ProtoPortal();
        renderedPlane.clearTarget();
        cursorPortalChain = List.of();
    }
    
    public static void onLeftClick() {
        undo();
    }
    
    private static void undo() {
        protoPortal.undo();
    }
    
    public static void onRightClick() {
        Vec3 cursorTarget = cursor.getTarget();
        
        if (cursorTarget == null) {
            return;
        }
        
        ClientLevel world = Minecraft.getInstance().level;
        
        if (world == null) {
            return;
        }
        
        protoPortal.tryPlaceCursor(
            cursorDimension != null ? cursorDimension : world.dimension(),
            cursorTarget
        );
        
        if (protoPortal.isComplete()) {
            finish();
        }
    }
    
    public static void clearCursorPointing() {
        cursor.clearTarget();
    }
    
    public static void updateDisplay() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        
        WithDim<Plane> limitingPlane = protoPortal.getCursorConstraintPlane();
        WithDim<Circle> limitingCircle = protoPortal.getCursorConstraintCircle();
        
        float partialTick = RenderStates.getPartialTick();
        Vec3 eyePos = player.getEyePosition(partialTick);
        Vec3 viewVec = player.getViewVector(partialTick);
        
        // update cursor
        Vec3 cursorPointing = null;
        Level pointingWorld = null;
        List<Portal> pointingChain = List.of();
        int alignment = IPConfig.getConfig().portalWandCursorAlignment;
        if (limitingPlane != null) {
            // the ray goes through portals until it reaches the dimension of the plane
            Vec3 fallbackHit = null;
            boolean isFirstSegment = true;
            for (RaySegment segment : collectRaySegments(player.level(), eyePos, viewVec, 64, player)) {
                if (segment.world().dimension() == limitingPlane.dimension()) {
                    Vec3 hit = limitingPlane.value().rayTrace(segment.start(), segment.direction());
                    if (hit != null) {
                        if (segment.isLast() || hit.distanceTo(segment.start()) <= segment.length()) {
                            cursorPointing = hit;
                            pointingWorld = segment.world();
                            pointingChain = segment.chain();
                            break;
                        }
                        else if (isFirstSegment) {
                            fallbackHit = hit;
                        }
                    }
                }
                isFirstSegment = false;
            }
            
            if (cursorPointing == null && fallbackHit != null) {
                cursorPointing = fallbackHit;
                pointingWorld = player.level();
            }
            
            if (cursorPointing != null) {
                // align it and then project onto plane
                // aligning may cause it to be out of the plane
                cursorPointing = WandUtil.alignOnBlocks(pointingWorld, cursorPointing, alignment);
                cursorPointing = limitingPlane.value().getProjection(cursorPointing);
                
                if (limitingCircle != null) {
                    // align it into the circle
                    cursorPointing = limitingCircle.value().projectToCircle(cursorPointing);
                }
            }
        }
        else {
            PortalUtils.PortalAwareRaytraceResult result = PortalUtils.portalAwareRayTrace(
                player.level(), eyePos, viewVec, 64, player
            );
            
            if (result != null && result.hitResult().getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                // if pointing at a block, use the aligned position on block
                pointingWorld = result.world();
                pointingChain = List.copyOf(result.portalsPassingThrough());
                cursorPointing = WandUtil.alignOnBlocks(
                    pointingWorld, result.hitResult().getLocation(), alignment
                );
            }
        }
        
        ResourceKey<Level> pointingDim = pointingWorld != null ? pointingWorld.dimension() : null;
        
        if (limitingPlane != null && limitingCircle == null) {
            renderedPlane.setTarget(
                new RenderedPlane(limitingPlane, 1.0),
                Helper.secondToNano(3.0)
            );
        }
        else {
            renderedPlane.setTarget(
                RenderedPlane.NONE, Helper.secondToNano(0.5)
            );
        }
        
        // remove cursor if the placement is invalid
        
        if (cursorPointing != null) {
            ProtoPortal pendingState = protoPortal.copy();
            boolean canPlace = pendingState.tryPlaceCursor(pointingDim, cursorPointing);
            if (!canPlace || !pendingState.isValidPlacement()) {
                cursorPointing = null;
                pendingState = null;
            }
            
            MutableComponent promptMessage = protoPortal.getPromptMessage(pendingState);
            if (promptMessage != null) {
                CustomTextOverlay.putText(
                    promptMessage
                );
            }
        }
        
        if (cursorPointing != null) {
            carryCursorThroughPortals(player.level().dimension(), pointingChain);
            cursorDimension = pointingDim;
            cursor.setTarget(cursorPointing, Helper.secondToNano(0.1));
        }
        else {
            cursor.clearTarget();
        }
    }
    
    /**
     * Moves the current animated cursor position into the space reached by the new portal chain.
     * This makes the cursor slide through a portal instead of lerping between unrelated spaces.
     */
    private static void carryCursorThroughPortals(
        ResourceKey<Level> playerDimension, List<Portal> newChain
    ) {
        List<Portal> oldChain = cursorPortalChain;
        ResourceKey<Level> oldOrigin = cursorChainOriginDimension;
        cursorPortalChain = newChain;
        cursorChainOriginDimension = playerDimension;
        
        // After the player teleports, the old cursor position is in an unrelated space, so it snaps.
        long teleportTime = ClientTeleportationManager.getLastTeleportGameTime();
        if (teleportTime != lastSeenTeleportTime) {
            lastSeenTeleportTime = teleportTime;
            cursor.clearTarget();
            return;
        }
        
        if (oldChain.equals(newChain) || oldOrigin != playerDimension) {
            return;
        }
        
        Vec3 current = cursor.getCurrent();
        if (current == null) {
            return;
        }
        
        // go back to the player's space and then forward along the new chain
        for (int i = oldChain.size() - 1; i >= 0; i--) {
            current = oldChain.get(i).inverseTransformPoint(current);
        }
        for (Portal portal : newChain) {
            current = portal.transformPoint(current);
        }
        
        cursor.startValue = current;
        cursor.endValue = current;
        cursor.startTime = cursor.timeSupplier.getTime();
    }
    
    /**
     * A part of the view ray that lies in one world.
     * The length is the distance to the portal that the ray enters next.
     * The last segment has no portal ahead and its length is the remaining distance.
     */
    private record RaySegment(
        Level world, Vec3 start, Vec3 direction, double length, boolean isLast, List<Portal> chain
    ) {}
    
    /**
     * Splits the view ray into segments by the portals it passes through.
     * Blocks do not stop the ray.
     */
    private static List<RaySegment> collectRaySegments(
        Level world, Vec3 start, Vec3 direction, double maxLength, Player player
    ) {
        List<RaySegment> result = new ArrayList<>();
        List<Portal> chain = new ArrayList<>();
        double remaining = maxLength;
        
        for (int i = 0; i < 6; i++) {
            Vec3 end = start.add(direction.scale(remaining));
            Optional<Pair<Portal, RayTraceResult>> portalHit = PortalUtils.raytracePortals(
                world, start, end, true, p -> p.isInteractableBy(player)
            );
            
            if (portalHit.isEmpty()) {
                result.add(new RaySegment(world, start, direction, remaining, true, List.copyOf(chain)));
                break;
            }
            
            Portal portal = portalHit.get().getFirst();
            Vec3 hitPos = portalHit.get().getSecond().hitPos();
            double distance = hitPos.distanceTo(start);
            result.add(new RaySegment(world, start, direction, distance, false, List.copyOf(chain)));
            chain.add(portal);
            
            Vec3 newDirection = portal.transformLocalVecNonScale(direction);
            start = portal.transformPoint(hitPos).add(newDirection.normalize().scale(0.001));
            direction = newDirection;
            world = portal.getDestinationWorld();
            remaining -= distance;
            
            if (remaining < 0) {
                break;
            }
        }
        
        return result;
    }
    
    /**
     * {@link PortalWandInteraction.RemoteCallables#finishPortalCreation(ServerPlayer, ProtoPortal)}
     */
    public static void finish() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        
        McRemoteProcedureCall.tellServerToInvoke(
            "qouteall.imm_ptl.peripheral.wand.PortalWandInteraction.RemoteCallables.finishPortalCreation",
            protoPortal.copy()
        );
        
        reset();
    }
    
    // ARGB
    private static final int colorOfFirstSideLeftBottom = 0xfffb00ff;
    private static final int colorOfFirstSideRightBottom = 0xffe63262;
    private static final int colorOfFirstSideLeftUp = 0xfffcef60;
    
    private static final int colorOfSecondSideLeftBottom = 0xffaeff57;
    private static final int colorOfSecondSideRightBottom = 0xff57ffd2;
    private static final int colorOfSecondSideLeftUp = 0xffbdb3ff;
    
    private static final int colorOfPlane = 0xffafd3fa;
    private static final int colorOfCircle = 0xff03fce3;
    private static final int colorOfFirstPortalArea = 0xfffc9003;
    private static final int colorOfFirstPortalArea2 = 0xffFF7D98;
    private static final int colorOfSecondPortalArea = 0xff60f2fc;
    private static final int colorOfSecondPortalArea2 = 0xff60f2fc;
    
    public static void render(
        PoseStack matrixStack,
        MultiBufferSource.BufferSource bufferSource,
        double camX, double camY, double camZ
    ) {
        LocalPlayer player = Minecraft.getInstance().player;
        
        if (player == null) {
            return;
        }
        
        // The rendered world can be a portal's destination world, so it is not taken from the player.
        ClientLevel renderedLevel = Minecraft.getInstance().level;
        if (renderedLevel == null) {
            return;
        }
        ResourceKey<Level> currDim = renderedLevel.dimension();
        
        VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderTypes.lines());
        Vec3 cameraPos = new Vec3(camX, camY, camZ);
        
        WithDim<Circle> circle = protoPortal.getCursorConstraintCircle();
        
        Vec3 renderedCursor = ClientPortalWandPortalCreation.cursor.getCurrent();
        
        if (circle != null && renderedCursor != null) {
            // the cursor interpolates along line
            // it may not always be on the circle
            renderedCursor = circle.value().projectToCircle(renderedCursor);
        }
        
        ProtoPortal renderedProtoPortal = protoPortal;
        
        if (renderedCursor != null) {
            ProtoPortal pending = protoPortal.copy();
            boolean canPlace = pending.tryPlaceCursor(
                cursorDimension != null ? cursorDimension : currDim, renderedCursor
            );
            
            if (canPlace) {
                renderedProtoPortal = pending;
            }
        }
        
        if (circle == null) {
            circle = protoPortal.getCursorConstraintCircle();
        }
        
        // render the proto-portal
        if (renderedProtoPortal.firstSide != null && currDim == renderedProtoPortal.firstSide.dimension) {
            WireRenderingHelper.renderSmallCubeFrame(
                vertexConsumer, cameraPos, renderedProtoPortal.firstSide.leftBottom,
                colorOfFirstSideLeftBottom, 1.0, matrixStack
            );
            
            if (renderedProtoPortal.firstSide.rightBottom != null) {
                WireRenderingHelper.renderSmallCubeFrame(
                    vertexConsumer, cameraPos, renderedProtoPortal.firstSide.rightBottom,
                    colorOfFirstSideRightBottom, 1.0, matrixStack
                );
            }
            if (renderedProtoPortal.firstSide.leftTop != null) {
                WireRenderingHelper.renderSmallCubeFrame(
                    vertexConsumer, cameraPos, renderedProtoPortal.firstSide.leftTop,
                    colorOfFirstSideLeftUp, 1.0, matrixStack
                );
                
                ClientWandUtil.renderPortalAreaGrid(
                    vertexConsumer,
                    cameraPos,
                    renderedProtoPortal.firstSide,
                    colorOfFirstPortalArea,
                    matrixStack
                );
            }
        }
        
        if (renderedProtoPortal.secondSide != null && currDim == renderedProtoPortal.secondSide.dimension) {
            WireRenderingHelper.renderSmallCubeFrame(
                vertexConsumer, cameraPos, renderedProtoPortal.secondSide.leftBottom,
                colorOfSecondSideLeftBottom, 1.0, matrixStack
            );
            
            if (renderedProtoPortal.secondSide.rightBottom != null) {
                WireRenderingHelper.renderSmallCubeFrame(
                    vertexConsumer, cameraPos, renderedProtoPortal.secondSide.rightBottom,
                    colorOfSecondSideRightBottom, 1.0, matrixStack
                );
            }
            if (renderedProtoPortal.secondSide.leftTop != null) {
                WireRenderingHelper.renderSmallCubeFrame(
                    vertexConsumer, cameraPos, renderedProtoPortal.secondSide.leftTop,
                    colorOfSecondSideLeftUp, 1.0, matrixStack
                );
                
                ClientWandUtil.renderPortalAreaGrid(
                    vertexConsumer,
                    cameraPos,
                    renderedProtoPortal.secondSide,
                    colorOfSecondPortalArea,
                    matrixStack
                );
            }
        }
        
        VertexConsumer debugLineStripConsumer = bufferSource.getBuffer(RenderTypes.lines());
        
        // render the circle
        WithDim<Circle> renderedCircle = circle != null ?
            circle : renderedProtoPortal.getCursorConstraintCircle();
        if (renderedCircle != null && renderedCircle.dimension() == currDim) {
            WireRenderingHelper.renderCircle(
                debugLineStripConsumer, cameraPos,
                renderedCircle.value(),
                colorOfCircle,
                matrixStack
            );
        }
        
        // render the plane (don't render the plane if renders circle)
        RenderedPlane currRenderedPlane = renderedPlane.getCurrent();
        if (currRenderedPlane != null &&
            currRenderedPlane.plane() != null &&
            currRenderedPlane.plane().dimension() == currDim
        ) {
            double scale = currRenderedPlane.scale();
            if (scale > 0.01) {
                WireRenderingHelper.renderPlane(
                    debugLineStripConsumer,
                    cameraPos, currRenderedPlane.plane().value(),
                    scale,
                    colorOfPlane,
                    matrixStack,
                    true
                );
            }
        }
    }
    
}
