package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.RenderBuffers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mutable;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.portal.animation.ClientPortalAnimationManagement;
import qouteall.imm_ptl.core.portal.animation.StableClientTimer;
import qouteall.imm_ptl.core.render.CrossPortalViewRendering;
import qouteall.imm_ptl.core.render.GuiPortalRendering;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.TransformationManager;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.Helper;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer implements IEGameRenderer {
    @Final
    @Shadow
    @Mutable
    private RenderTarget mainRenderTarget;
    
    @Final
    @Shadow
    @Mutable
    private RenderBuffers renderBuffers;
    
    // Improved transparency would mix up the render targets of portal views.
    @Inject(
        method = "extract",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Options;extractRenderState(Lnet/minecraft/client/renderer/state/OptionsRenderState;)V",
            shift = At.Shift.AFTER
        )
    )
    private void ip_disableImprovedTransparencyInPortalView(CallbackInfo ci) {
        if (WorldRenderInfo.isRendering()) {
            gameRenderState.optionsRenderState.improvedTransparency = false;
        }
    }
    
    @Override
    public void ip_setFrameBuffer(RenderTarget buffer) {
        mainRenderTarget = buffer;
    }
    
    @Override
    public void ip_setRenderBuffers(RenderBuffers renderBuffers) {
        this.renderBuffers = renderBuffers;
    }
    
    // Vanilla clears the whole depth buffer before the hand pass.
    // In a portal view that would erase the depth of the outer view, so translucents and clouds drawn later would not be occluded.
    @WrapOperation(
        method = "render3dHud",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"
        )
    )
    private void ip_skipDepthClearInPortalView(
        CommandEncoder encoder, GpuTexture depthTexture, double clearDepth, Operation<Void> original
    ) {
        if (!ip_shouldRenderHand()) {
            return;
        }
        original.call(encoder, depthTexture, clearDepth);
    }
    
    @Shadow
    @Final
    @Mutable
    private Lightmap lightmap;
    
    @Shadow
    @Final
    @Mutable
    private LightmapRenderStateExtractor lightmapRenderStateExtractor;
    
    @Shadow
    @Final
    @Mutable
    private GameRenderState gameRenderState;
    
    @Shadow
    private void extractWindow() {}
    
    @Shadow
    private void extractCamera(DeltaTracker deltaTracker, float worldPartialTicks) {}
    
    @Unique
    private boolean ip_hideHand;
    
    // The main view always renders the hand.
    // The flag is only read while a portal view is rendering.
    @Unique
    private boolean ip_shouldRenderHand() {
        return !WorldRenderInfo.isRendering() || !ip_hideHand;
    }
    
    @Shadow
    @Final
    private FogRenderer fogRenderer;
    @Shadow
    @Final
    @Mutable
    private Camera mainCamera;
    
    @Shadow
    @Final
    private Minecraft minecraft;
    
    @Shadow
    protected abstract void bobView(CameraRenderState cameraState, PoseStack poseStack);
    
    @Shadow @Final private static Logger LOGGER;
    
    @Shadow
    @Final
    private GlobalSettingsUniform globalSettingsUniform;
    
    @Inject(method = "extract", at = @At("HEAD"))
    private void onFarBeforeRendering(
        DeltaTracker deltaTracker, boolean renderWorldIn, CallbackInfo ci
    ) {
        ProfilerFiller profilerFiller = Profiler.get();
        profilerFiller.push("ip_pre_total_render");
        IPGlobal.PRE_TOTAL_RENDER_TASK_LIST.processTasks();
        profilerFiller.pop();
        if (minecraft.level == null) {
            return;
        }
        if (!renderWorldIn) { // when respawning, it will runTick and execute rendering
            return;
        }
        profilerFiller.push("ip_pre_render");
        // Note do not use delta tick. use partial tick.
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        RenderStates.updatePreRenderInfo(partialTick);
        StableClientTimer.update(
            minecraft.level.getGameTime(), partialTick
        );
        ClientPortalAnimationManagement.update(); // must update before teleportation
        ClientTeleportationManager.manageTeleportation(false);
        
        // The camera was updated before the teleportation of this frame.
        // Without a second update, the level extraction would use the pre-teleport camera position,
        // which shows one frame of the wrong view and discovers terrain around the wrong position.
        if (ClientTeleportationManager.isTeleportingFrame) {
            mainCamera.update(deltaTracker);
            mainCamera.attributeProbe().tick(
                minecraft.level, FogRendererContext.getBiomeSamplingPos(mainCamera.position())
            );
        }
        
        IPGlobal.PRE_GAME_RENDER_EVENT.invoker().run();
        if (IPCGlobal.earlyRemoteUpload) {
            MyRenderHelper.earlyRemoteUpload();
        }
        profilerFiller.pop();
        
        RenderStates.frameIndex++;
    }
    
    //before rendering world (not triggered when rendering portal)
    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"
        )
    )
    private void onBeforeRenderingCenter(CallbackInfo ci) {
        PortalRenderer.switchToCorrectRenderer();
        
        IPCGlobal.renderer.prepareRendering();
    }
    
    //after rendering world (not triggered when rendering portal)
    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
            shift = At.Shift.AFTER
        )
    )
    private void onAfterRenderingCenter(CallbackInfo ci) {
        IPCGlobal.renderer.finishRendering();
        
        RenderStates.onTotalRenderEnd();
        
        GuiPortalRendering._onGameRenderEnd();
        
        if (IPCGlobal.lateClientLightUpdate) {
            ProfilerFiller profilerFiller = Profiler.get();
            profilerFiller.push("ip_late_update_light");
            MyRenderHelper.lateUpdateLight();
            profilerFiller.pop();
        }
    }
    
    //special rendering in third person view
    @Redirect(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"
        )
    )
    private void redirectRenderingWorld(GameRenderer gameRenderer) {
        if (CrossPortalViewRendering.renderCrossPortalView()) {
            return;
        }
        
        gameRenderer.renderLevel();
    }
    
    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void onRenderCenterEnded(CallbackInfo ci) {
        IPCGlobal.renderer.onHandRenderingEnded();
    }
    
    @WrapOperation(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"
        )
    )
    private void wrapRenderLevel(
        LevelRenderer instance, GraphicsResourceAllocator graphicsResourceAllocator,
        boolean renderOutline, CameraRenderState cameraState, GpuBufferSlice fogBuffer,
        boolean consistentDepthRequired, Operation<Void> original
    ) {
        original.call(
            instance, graphicsResourceAllocator, renderOutline, cameraState, fogBuffer,
            consistentDepthRequired
        );
        
        IPCGlobal.renderer.onBeforeHandRendering(new Matrix4f(cameraState.viewRotationMatrix));
    }
    
    //resize all world renderers when resizing window
    @Inject(method = "Lnet/minecraft/client/renderer/GameRenderer;resize(II)V", at = @At("RETURN"))
    private void onOnResized(int int_1, int int_2, CallbackInfo ci) {
        if (ClientWorldLoader.getIsInitialized()) {
            ClientWorldLoader.WORLD_RENDERER_MAP.values().stream()
                .filter(
                    worldRenderer -> worldRenderer != minecraft.levelRenderer
                )
                .forEach(
                    worldRenderer -> worldRenderer.resize(int_1, int_2)
                );
        }
    }
    
    private static boolean portal_isRenderingHand = false;
    
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void onRenderHandBegins(CameraRenderState cameraState, PlayerRenderState playerState, GpuTextureView depthTextureView, CallbackInfo ci) {
        if (!ip_shouldRenderHand()) {
            ci.cancel();
            return;
        }
        portal_isRenderingHand = true;
    }
    
    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void onRenderHandEnds(CameraRenderState cameraState, PlayerRenderState playerState, GpuTextureView depthTextureView, CallbackInfo ci) {
        portal_isRenderingHand = false;
    }
    
    // not using ModifyArgs because ModifyArgs seems broken on Forge
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 0
    )
    private float modifyBobViewTranslateX(float f) {
        if (portal_isRenderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }
    
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 1
    )
    private float modifyBobViewTranslateY(float f) {
        if (portal_isRenderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }
    
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 2
    )
    private float modifyBobViewTranslateZ(float f) {
        if (portal_isRenderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }


//    @Redirect(
//        method = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
//        at = @At(
//            value = "INVOKE",
//            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"
//        )
//    )
//    private void redirectBobViewTranslate(PoseStack matrixStack, float x, float y, float z) {
//        if (portal_isRenderingHand) {
//            matrixStack.translate(x, y, z);
//        }
//        else {
//            double multiplier = RenderStates.getViewBobbingOffsetMultiplier();
//            matrixStack.translate(
//                x * multiplier, y * multiplier, z * multiplier
//            );
//        }
//    }
    
    // make sure that the portal rendering basic projection matrix is right
    // the basic projection matrix does not contain view bobbing
    @Inject(method = "extractCamera", at = @At("RETURN"))
    private void ip_fixProjectionAfterExtract(DeltaTracker deltaTracker, float a, CallbackInfo ci) {
        Matrix4f projection = gameRenderState.levelRenderState.cameraRenderState.projectionMatrix;
        if (PortalRendering.isRendering()) {
            if (RenderStates.basicProjectionMatrix != null) {
                projection.set(RenderStates.basicProjectionMatrix);
            }
            else {
                LOGGER.error("[iPortal] Projection matrix state abnormal");
            }
        }
        else {
            RenderStates.basicProjectionMatrix = new Matrix4f(projection);
        }
    }
    
    @Override
    public void ip_setLightmap(Lightmap newLightmap, LightmapRenderStateExtractor extractor) {
        lightmap = newLightmap;
        lightmapRenderStateExtractor = extractor;
    }
    
    @Override
    public Lightmap ip_getLightmap() {
        return lightmap;
    }
    
    @Override
    public LightmapRenderStateExtractor ip_getLightmapExtractor() {
        return lightmapRenderStateExtractor;
    }
    
    @Override
    public GameRenderState ip_getGameRenderState() {
        return gameRenderState;
    }
    
    @Shadow
    @Final
    @Mutable
    private FeatureRenderDispatcher featureRenderDispatcher;
    
    @Override
    public FeatureRenderDispatcher ip_getFeatureRenderDispatcher() {
        return featureRenderDispatcher;
    }
    
    @Override
    public void ip_setFeatureRenderDispatcher(FeatureRenderDispatcher dispatcher) {
        featureRenderDispatcher = dispatcher;
    }
    
    @Override
    public void ip_setGameRenderState(GameRenderState state) {
        gameRenderState = state;
    }
    
    @Override
    public void ip_renderPortalView(DeltaTracker deltaTracker) {
        float worldPartialTicks = deltaTracker.getGameTimeDeltaPartialTick(false);
        
        mainCamera.update(deltaTracker);
        // The probe samples the biome at the portal destination.
        // The virtual camera moves with the player, so sampling there would change the biome colors.
        mainCamera.attributeProbe().tick(
            minecraft.level, FogRendererContext.getBiomeSamplingPos(mainCamera.position())
        );
        ip_extractFogBeforeUpdate(deltaTracker, worldPartialTicks);
        
        extractWindow();
        minecraft.options.extractRenderState(gameRenderState.optionsRenderState);
        ip_disableImprovedTransparencyInPortalView(null);
        lightmapRenderStateExtractor.extract(gameRenderState.lightmapRenderState, 1.0F);
        lightmap.render(gameRenderState.lightmapRenderState);
        extractCamera(deltaTracker, worldPartialTicks);
        ip_writeGlobalSettings(deltaTracker, gameRenderState);
        
        // The level renderer has a fresh gizmo collector for each portal view.
        // The gizmos of the portal view must not end up in the collector of the outer view.
        try (Gizmos.TemporaryCollection ignored = minecraft.levelExtractor.collectPerFrameMainThreadGizmos()) {
            minecraft.levelExtractor.extract(deltaTracker, mainCamera, worldPartialTicks);
        }
        
        // Vanilla only writes the diffuse light directions when the client changes level.
        MyGameRenderer.resetDiffuseLighting();
        
        ((GameRenderer) (Object) this).renderLevel();
    }
    
    // The terrain update inside LevelRenderer.update reads the fog data of the view.
    // The camera extraction that sets it only comes after, so the fog data of a reused state would be stale.
    @Unique
    private void ip_extractFogBeforeUpdate(DeltaTracker deltaTracker, float worldPartialTicks) {
        gameRenderState.levelRenderState.cameraRenderState.fogData = fogRenderer.setupFog(
            mainCamera,
            minecraft.options.getEffectiveRenderDistance(),
            deltaTracker,
            ((GameRenderer) (Object) this).bossOverlayWorldDarkening(worldPartialTicks),
            minecraft.level,
            false
        );
    }
    
    // The vanilla chunk shaders read the camera position from the global settings uniform.
    // Vanilla only writes it once per frame, so a portal view has to write its own camera position.
    @Unique
    private void ip_writeGlobalSettings(DeltaTracker deltaTracker, GameRenderState state) {
        globalSettingsUniform.update(
            state.windowRenderState.width,
            state.windowRenderState.height,
            state.optionsRenderState.glintStrength,
            minecraft.level == null ? 0L : minecraft.level.getGameTime(),
            deltaTracker.getGameTimeDeltaPartialTick(false),
            state.optionsRenderState.menuBackgroundBlurriness,
            state.levelRenderState.cameraRenderState.pos,
            state.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS
        );
    }
    
    @Override
    public void ip_restoreGlobalSettings(DeltaTracker deltaTracker, GameRenderState outerState) {
        ip_writeGlobalSettings(deltaTracker, outerState);
    }
    
    
    @Override
    public boolean ip_getDoRenderHand() {
        return !ip_hideHand;
    }
    
    @Override
    public void ip_setDoRenderHand(boolean cond) {
        ip_hideHand = !cond;
    }
    
    @Override
    public FogRenderer ip_getFogRenderer() {
        return fogRenderer;
    }
    
    @Override
    public void ip_setCamera(Camera camera_) {
        mainCamera = camera_;
    }
    
    @Override
    public void ip_setIsRenderingPanorama(boolean cond) {
        // Vanilla no longer has a panorama mode flag in the game renderer.
    }
    
    
    // The improved transparency allocates many full screen targets, and a portal view is drawn many times per frame.
    // Portal views use the classic transparency.
    @Inject(method = "useImprovedTransparency", at = @At("RETURN"), cancellable = true)
    private void ip_classicTransparencyInPortalView(CallbackInfoReturnable<Boolean> cir) {
        if (PortalRendering.isRendering()) {
            cir.setReturnValue(false);
        }
    }
}
