package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationClient;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEFeatureRenderDispatcher;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.mixin.client.render.IERenderSystem;
import qouteall.imm_ptl.core.mixin.client.render.IESectionRenderDispatcher;
import qouteall.imm_ptl.core.render.context_management.DimensionRenderHelper;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.my_util.LimitedLogger;

import java.util.Stack;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public class MyGameRenderer {
    public static final Minecraft client = Minecraft.getInstance();
    
    private static final LimitedLogger limitedLogger = new LimitedLogger(10);
    
//    public static final int MAX_SECONDARY_BUFFER_NUM = 2;
    
    // portal rendering and outer world rendering uses different buffer builder storages
    private static Stack<RenderBuffers> secondaryRenderBuffers = new Stack<>();
    private static int usingRenderBuffersObjectNum = 0;
    
    // the vanilla visibility sections discovery code is multithreaded
    // when the player teleports through a portal, on the first frame it will not work normally
    // so use IP's non-multi-threaded algorithm at the first frame
    public static int vanillaTerrainSetupOverride = 0;
    
    public static boolean enablePortalCaveCulling = true;
    
    public static void init() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            secondaryRenderBuffers.forEach(RenderBuffers::close);
            secondaryRenderBuffers.clear();
            IPSubmitNodePool.clearPool();
        });
    }
    
    // Vanilla ends the frame of its own render buffers only, and that call reaches this class again through the mixin.
    public static boolean endingSecondaryFrames = false;
    
    /**
     * Ends the frame of every pooled render buffers object.
     * Their staged vertex buffers otherwise never recycle the GPU buffers that portal views acquire.
     */
    public static void endFrameOfSecondaryRenderBuffers() {
        endingSecondaryFrames = true;
        try {
            for (RenderBuffers renderBuffers : secondaryRenderBuffers) {
                renderBuffers.endFrame();
            }
        }
        finally {
            endingSecondaryFrames = false;
        }
    }
    
    @Nullable
    private static RenderBuffers acquireRenderBuffersObject() {
//        if (usingRenderBuffersObjectNum >= MAX_SECONDARY_BUFFER_NUM) {
//            return null;
//        }
        usingRenderBuffersObjectNum++;
        
        if (secondaryRenderBuffers.isEmpty()) {
            return new RenderBuffers(0);
        }
        else {
            return secondaryRenderBuffers.pop();
        }
    }
    
    private static final Stack<GameRenderState> gameRenderStatePool = new Stack<>();
    
    private static GameRenderState acquireGameRenderState() {
        return gameRenderStatePool.isEmpty() ? new GameRenderState() : gameRenderStatePool.pop();
    }
    
    private static void returnGameRenderState(GameRenderState state) {
        gameRenderStatePool.push(state);
    }
    
    private static void returnRenderBuffersObject(RenderBuffers renderBuffers) {
        usingRenderBuffersObjectNum--;
        secondaryRenderBuffers.push(renderBuffers);
    }
    
    public static void renderWorldNew(
        WorldRenderInfo worldRenderInfo,
        Consumer<Runnable> invokeWrapper
    ) {
        boolean isOutermost = !WorldRenderInfo.isRendering();
        if (isOutermost) {
            IPDistantHorizonsCompat.beforeOuterPortalView();
        }
        
        WorldRenderInfo.pushRenderInfo(worldRenderInfo);
        
        switchAndRenderTheWorld(
            worldRenderInfo.world,
            worldRenderInfo.cameraPos,
            worldRenderInfo.cameraPos,
            invokeWrapper,
            worldRenderInfo.renderDistance,
            worldRenderInfo.doRenderHand
        );
        
        WorldRenderInfo.popRenderInfo();
        
        if (isOutermost) {
            IPDistantHorizonsCompat.afterOuterPortalView();
        }
    }
    
    private static void switchAndRenderTheWorld(
        ClientLevel newWorld,
        Vec3 thisTickCameraPos,
        Vec3 lastTickCameraPos,
        Consumer<Runnable> invokeWrapper,
        int renderDistance,
        boolean doRenderHand
    ) {
        // The smart cull flag is set back to this value after the portal view is rendered.
        boolean oldSmartCull = client.smartCull;
        
        if (!enablePortalCaveCulling) {
            client.smartCull = false;
        }
        
        if (!PortalRendering.shouldEnableSodiumCaveCulling()) {
            client.smartCull = false;
        }
        
        ResourceKey<Level> newDimension = newWorld.dimension();
        
        LevelRenderer worldRenderer = ClientWorldLoader.getWorldRenderer(newDimension);
        
        CHelper.checkGlError();
        
        IEGameRenderer ieGameRenderer = (IEGameRenderer) client.gameRenderer;
        DimensionRenderHelper helper =
            ClientWorldLoader.getDimensionRenderHelper(newDimension);
        Camera newCamera = new Camera();
        newCamera.setLevel(newWorld);
        newCamera.setEntity(client.getCameraEntity());
        ((IECamera) newCamera).ip_copyFovModifiers(client.gameRenderer.mainCamera());
        ((IECamera) newCamera).ip_setCameraY(
            ((IECamera) client.gameRenderer.mainCamera()).ip_getCameraY(),
            ((IECamera) client.gameRenderer.mainCamera()).ip_getLastCameraY()
        );
        
        // store old state
        ClientLevel oldWorld = client.level;
        LevelRenderer oldWorldRenderer = client.levelRenderer;
        Lightmap oldLightmap = ieGameRenderer.ip_getLightmap();
        LightmapRenderStateExtractor oldLightmapExtractor = ieGameRenderer.ip_getLightmapExtractor();
        GameRenderState oldGameRenderState = ieGameRenderer.ip_getGameRenderState();
        LevelRenderState oldLevelRenderState = ((IEWorldRenderer) worldRenderer).ip_getLevelRenderState();
        SimpleGizmoCollector oldGizmoCollector = ((IEWorldRenderer) worldRenderer).ip_getCollectedGizmos();
        GameRenderState newGameRenderState = acquireGameRenderState();
        boolean oldNoClip = client.player.noPhysics;
        boolean oldDoRenderHand = ieGameRenderer.ip_getDoRenderHand();
        ObjectArrayList<SectionRenderDispatcher.RenderSection> oldChunkInfoList =
            ((IEWorldRenderer) oldWorldRenderer).portal_getChunkInfoList();
        HitResult oldCrosshairTarget = client.hitResult;
        Camera oldCamera = client.gameRenderer.mainCamera();
        RenderBuffers oldRenderBuffers = ((IEWorldRenderer) worldRenderer).ip_getRenderBuffers();
        RenderBuffers oldClientRenderBuffers = client.gameRenderer.renderBuffers();
        // The section dispatcher of a level renderer is created on its first extraction,
        // so a level renderer that has never been drawn does not have one yet.
        SectionRenderDispatcher oldSectionDispatcher = worldRenderer.sectionRenderDispatcher();
        SectionBufferBuilderPack oldSectionRenderDispatcherFixedBuffers = oldSectionDispatcher != null ?
            ((IESectionRenderDispatcher) oldSectionDispatcher).ip_getFixedBuffers() :
            oldRenderBuffers.fixedBufferPack();
        Frustum oldFrustum = ((IEWorldRenderer) worldRenderer).portal_getFrustum();
        FrustumCuller oldFrustumCuller = SodiumInterface.frustumCuller;
        
        // the projection matrix contains view bobbing.
        // the view bobbing is related with scale
        Matrix4f oldProjectionMatrix = IPRenderSystem.getProjectionMatrix();
        Matrix4fStack oldModelViewStack = IERenderSystem.ip_getModelViewStack();
        
        ObjectArrayList<SectionRenderDispatcher.RenderSection> newChunkInfoList =
            VisibleSectionDiscovery.takeList();
        ((IEWorldRenderer) oldWorldRenderer).portal_setChunkInfoList(newChunkInfoList);
        boolean ip_markedOuterRenderer = SectionUploadGuard.enter(oldWorldRenderer, worldRenderer);
        
        Object irisPipeline = IrisInterface.invoker.getPipeline(worldRenderer);
        // the nested render switches Iris's current pipeline to the destination dimension
        Object irisCurrentPipeline = IrisInterface.invoker.getCurrentPipeline();
        
        // switch (note: it will no longer switch the world that client player is in )
        ((IEMinecraftClient) client).ip_setWorldRenderer(worldRenderer);
        client.level = newWorld;
        ieGameRenderer.ip_setLightmapOf(helper);
        ieGameRenderer.ip_setGameRenderState(newGameRenderState);
        ((IEWorldRenderer) worldRenderer).ip_setLevelRenderState(newGameRenderState.levelRenderState);
        
        // The extractor of the destination world fills the state that the level renderer draws from.
        LevelExtractor portalExtractor = ClientWorldLoader.getExtractorOfRenderer(worldRenderer);
        LevelRenderState oldExtractorState = null;
        if (portalExtractor != null) {
            oldExtractorState = ((IELevelExtractor) portalExtractor).ip_getLevelRenderState();
            ((IELevelExtractor) portalExtractor).ip_setLevelRenderState(newGameRenderState.levelRenderState);
        }
        
        // A portal view of the same dimension shares the level renderer with the outer view.
        // Without a separate collector, the portal view would take the gizmos of the outer view.
        ((IEWorldRenderer) worldRenderer).ip_setCollectedGizmos(new SimpleGizmoCollector());
        
        client.player.noPhysics = true;
        ieGameRenderer.ip_setDoRenderHand(doRenderHand);
        
        FogRendererContext.swappingManager.pushSwapping(newDimension);
        ((IEParticleManager) client.particleEngine).ip_setWorld(newWorld);
        if (BlockManipulationClient.remotePointedDim == newDimension) {
            client.hitResult = BlockManipulationClient.remoteHitResult;
        }
        if (!PortalRendering.shouldRenderHitResult()) {
            client.hitResult = null;
        }
        ieGameRenderer.ip_setCamera(newCamera);
        
        RenderBuffers newRenderBuffers = null;
        if (IPGlobal.useSecondaryEntityVertexConsumer) {
            newRenderBuffers = acquireRenderBuffersObject();
            if (newRenderBuffers != null) {
                ((IEWorldRenderer) worldRenderer).ip_setRenderBuffers(newRenderBuffers);
                ((IEMinecraftClient) client).ip_setRenderBuffers(newRenderBuffers);
                
                /*
                  the vanilla buffer pack may be used by {@link net.minecraft.client.renderer.MultiBufferSource.BufferSource}
                  The BufferSource does not always immediately finish building.
                  Reusing that may cause "Already Building" error in Buffer Builder when doing main-thread chunk rebuilding.
                  This does not occur in vanilla because vanilla does main-thread chunk rebuilding before entity rendering. With portal rendering it could do chunk rebuilding after some entity rendering.
                 */
                if (oldSectionDispatcher != null) {
                    ((IESectionRenderDispatcher) oldSectionDispatcher)
                        .ip_setFixedBuffers(newRenderBuffers.fixedBufferPack());
                }
            }
        }
        
        Object newSodiumContext = SodiumInterface.invoker.createNewContext(renderDistance);
        SodiumInterface.invoker.switchContextWithCurrentWorldRenderer(newSodiumContext);
        
        IERenderSystem.ip_setModelViewStack(new Matrix4fStack(16));
        
        // A portal view of the same dimension shares the level renderer with the outer view.
        // So the portal view gets its own submitted nodes and the staged vertex buffer of its own render buffers.
        SubmitNodeStorage submitNodeStorage = ((IEWorldRenderer) worldRenderer).ip_getSubmitNodeStorage();
        FeatureRenderDispatcher oldFeatureDispatcher = ((IEWorldRenderer) worldRenderer).ip_getFeatureRenderDispatcher();
        // The game renderer may hold the dispatcher of an outer portal view instead of the one of this level renderer.
        // A nested portal view must give back the one it found, or the outer view's hand would use a dispatcher that is in use.
        FeatureRenderDispatcher oldGameFeatureDispatcher = ieGameRenderer.ip_getFeatureRenderDispatcher();
        FeatureRenderDispatcher portalFeatureDispatcher = IPFeatureDispatcherPool.acquire(
            oldFeatureDispatcher, ((IEWorldRenderer) worldRenderer).ip_getRenderBuffers()
        );
        ((IEWorldRenderer) worldRenderer).ip_setFeatureRenderDispatcher(portalFeatureDispatcher);
        ieGameRenderer.ip_setFeatureRenderDispatcher(portalFeatureDispatcher);
        IPSubmitNodePool.push(submitNodeStorage);
        
        IrisInterface.invoker.setPipeline(worldRenderer, null);
        
        try {
            //invoke rendering
            Profiler.get().push("render_portal_content");
            invokeWrapper.accept(() -> {
                ieGameRenderer.ip_renderPortalView(client.getDeltaTracker());
            });
            Profiler.get().pop();
            
            RenderStates.portalSectionsRenderedThisFrame += SodiumInterface.invoker.getVisibleSectionCount();
            
            SodiumInterface.invoker.switchContextWithCurrentWorldRenderer(newSodiumContext);
        }
        finally {
            //recover
        
            ((IEMinecraftClient) client).ip_setWorldRenderer(oldWorldRenderer);
            client.level = oldWorld;
            ieGameRenderer.ip_setLightmap(oldLightmap, oldLightmapExtractor);
            ieGameRenderer.ip_setGameRenderState(oldGameRenderState);
            ((IEWorldRenderer) worldRenderer).ip_setLevelRenderState(oldLevelRenderState);
            if (portalExtractor != null) {
                ((IELevelExtractor) portalExtractor).ip_setLevelRenderState(oldExtractorState);
            }
            ((IEWorldRenderer) worldRenderer).ip_setCollectedGizmos(oldGizmoCollector);
            returnGameRenderState(newGameRenderState);
            client.player.noPhysics = oldNoClip;
            ieGameRenderer.ip_setDoRenderHand(oldDoRenderHand);
        
            ((IEParticleManager) client.particleEngine).ip_setWorld(oldWorld);
            client.hitResult = oldCrosshairTarget;
            ieGameRenderer.ip_setCamera(oldCamera);
        
            FogRendererContext.swappingManager.popSwapping();
        
            ((IEWorldRenderer) oldWorldRenderer).portal_setChunkInfoList(oldChunkInfoList);
            VisibleSectionDiscovery.returnList(newChunkInfoList);
            SectionUploadGuard.exit(oldWorldRenderer, worldRenderer, ip_markedOuterRenderer);
        
            ((IEWorldRenderer) worldRenderer).ip_setRenderBuffers(oldRenderBuffers);
            ((IEMinecraftClient) client).ip_setRenderBuffers(oldClientRenderBuffers);
            // The dispatcher may have been created during the portal render with the buffers of the portal view.
            SectionRenderDispatcher currentSectionDispatcher = worldRenderer.sectionRenderDispatcher();
            if (currentSectionDispatcher != null) {
                ((IESectionRenderDispatcher) currentSectionDispatcher)
                    .ip_setFixedBuffers(oldSectionRenderDispatcherFixedBuffers);
            }
            if (newRenderBuffers != null) {
                returnRenderBuffersObject(newRenderBuffers);
            }
        
            ((IEWorldRenderer) worldRenderer).portal_setFrustum(oldFrustum);
        
            IPRenderSystem.setProjectionMatrix(oldProjectionMatrix, ProjectionType.PERSPECTIVE);
            IERenderSystem.ip_setModelViewStack(oldModelViewStack);
            ieGameRenderer.ip_restoreGlobalSettings(client.getDeltaTracker(), oldGameRenderState);
            SodiumInterface.frustumCuller = oldFrustumCuller;
            
            ((IEWorldRenderer) worldRenderer).ip_setFeatureRenderDispatcher(oldFeatureDispatcher);
            ieGameRenderer.ip_setFeatureRenderDispatcher(oldGameFeatureDispatcher);
            IPFeatureDispatcherPool.release(portalFeatureDispatcher);
            IPSubmitNodePool.pop(submitNodeStorage);
        
            IrisInterface.invoker.setPipeline(worldRenderer, irisPipeline);
            // restore the outer pipeline, otherwise hand and GUI use the destination pipeline
            IrisInterface.invoker.setCurrentPipeline(irisCurrentPipeline);
        }
        
        client.getEntityRenderDispatcher()
            .prepare(oldCamera, client.crosshairPickEntity);
        
        CHelper.checkGlError();
        
        client.smartCull = oldSmartCull;
    }
    
    /**
     * {@link LevelRenderer#renderLevel}
     */
    @IPVanillaCopy
    public static void resetDiffuseLighting() {
        ClientLevel world = client.level;
        assert world != null;
        Lighting lighting = client.gameRenderer.lighting();
        lighting.updateLevel(world.dimensionType().cardinalLightType());
        lighting.setupFor(Lighting.Entry.LEVEL);
    }
    
    
}
