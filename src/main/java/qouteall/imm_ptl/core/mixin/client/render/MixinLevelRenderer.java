package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FramePass;
import qouteall.imm_ptl.core.compat.IPEntityCullingCompat;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import qouteall.imm_ptl.core.portal.Portal;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayDeque;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.EntityRenderBoundsRecorder;
import qouteall.imm_ptl.core.render.IPSubmitNodePool;
import qouteall.imm_ptl.core.render.ImmPtlViewArea;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.OverlayRendering;
import qouteall.imm_ptl.core.render.VisibleSectionDiscovery;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.Helper;

@SuppressWarnings("JavadocReference")
@Mixin(value = LevelRenderer.class)
public abstract class MixinLevelRenderer implements IEWorldRenderer {
    
    @Shadow
    private ClientLevel level;
    
    @Shadow
    @Final
    private EntityRenderDispatcher entityRenderDispatcher;
    
    @Shadow
    @Final
    private Minecraft minecraft;
    
    @Shadow
    private ViewArea viewArea;
    
    @Shadow
    protected abstract EntityRenderState extractEntity(Entity entity, float partialTick);
    
    @Shadow
    @Final
    private SubmitNodeStorage submitNodeStorage;
    
    @Shadow
    @Final
    private FeatureRenderDispatcher featureRenderDispatcher;
    
    @Mutable
    @Shadow
    @Final
    private RenderBuffers renderBuffers;
    
    @Shadow
    @Final
    @Mutable
    private SimpleGizmoCollector collectedGizmos;
    
    @Override
    public SimpleGizmoCollector ip_getCollectedGizmos() {
        return collectedGizmos;
    }
    
    @Override
    public void ip_setCollectedGizmos(SimpleGizmoCollector collector) {
        collectedGizmos = collector;
    }
    
    @Shadow
    private int lastViewDistance;
    
    @Shadow
    private @Nullable SectionRenderDispatcher sectionRenderDispatcher;
    
    @Shadow
    @Final
    @Mutable
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
    
    @Shadow private @Nullable RenderTarget entityOutlineTarget;
    
    @Shadow
    @Final
    private LevelTargetBundle targets;
    
    private record SavedTargets(
        ResourceHandle<RenderTarget> main,
        ResourceHandle<RenderTarget> translucent,
        ResourceHandle<RenderTarget> itemEntity,
        ResourceHandle<RenderTarget> particles,
        ResourceHandle<RenderTarget> weather,
        ResourceHandle<RenderTarget> clouds,
        ResourceHandle<RenderTarget> entityOutline
    ) {}
    
    @Unique
    private final ArrayDeque<SavedTargets> ip_savedTargets = new ArrayDeque<>();
    
    // A portal view of the same dimension uses this level renderer inside the outer frame graph.
    // The target handles belong to the outer frame graph, so they are set aside while the inner one is built.
    // A stale handle would make the inner graph reference passes that only exist in the outer graph.
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void ip_saveOuterTargets(CallbackInfo ci) {
        ip_savedTargets.push(new SavedTargets(
            targets.main, targets.translucent, targets.itemEntity,
            targets.particles, targets.weather, targets.clouds, targets.entityOutline
        ));
        targets.clear();
    }
    
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void ip_restoreOuterTargets(CallbackInfo ci) {
        SavedTargets saved = ip_savedTargets.pop();
        targets.main = saved.main();
        targets.translucent = saved.translucent();
        targets.itemEntity = saved.itemEntity();
        targets.particles = saved.particles();
        targets.weather = saved.weather();
        targets.clouds = saved.clouds();
        targets.entityOutline = saved.entityOutline();
    }
    
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;submitEntities(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"
        )
    )
    private void onAfterCutoutRendering(CallbackInfo ci, @Local(argsOnly = true) Matrix4fc modelView) {
        CrossPortalEntityRenderer.onBeginRenderingEntitiesAndBlockEntities(new Matrix4f(modelView));
    }
    
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderTranslucentFeatures()V"
        )
    )
    private void onMyBeforeTranslucentRendering(CallbackInfo ci, @Local(argsOnly = true) Matrix4fc modelViewC, @Local(argsOnly = true) GpuBufferSlice shaderFog) {
        Matrix4f modelView = new Matrix4f(modelViewC);
        if (IrisInterface.invoker.isIrisPresent() && !IrisInterface.invoker.isShaders()) {
            // Iris buffers every entity draw until just before the translucent layer.
            // Without flushing here the entities of this world would be drawn on top of the portal views.
            // The portal clipping must be active while flushing, as it is when entities are submitted.
            if (PortalRendering.isRendering()) {
                FrontClipping.setupInnerClipping(
                    PortalRendering.getActiveClippingPlane(), modelView, 0
                );
            }
            renderBuffers.bufferSource().endBatch();
            FrontClipping.disableClipping();
        }
        
        IPCGlobal.renderer.onBeforeTranslucentRendering(modelView);
        
        ip_copyDepthToTransparencyTargets();
        
        RenderSystem.setShaderFog(shaderFog);
        
        MyGameRenderer.resetDiffuseLighting();
        
        FrontClipping.disableClipping();
        
        OverlayRendering.flushPendingOverlays();
        
        // The translucent entity features are drawn with the portal clipping.
        FrontClipping.updateInnerClipping(modelView);
    }
    
    // Vanilla copies the main depth into the transparency targets before the translucent features are drawn.
    // The portal views are drawn after that copy, so the targets would not occlude what is behind a portal.
    // Without a new copy, translucent terrain, particles and items behind a portal show up inside it.
    // The targets are null when the transparency chain is not used, such as inside a portal view.
    @Unique
    private void ip_copyDepthToTransparencyTargets() {
        if (targets.main == null) {
            return;
        }
        
        RenderTarget mainTarget = targets.main.get();
        ip_copyDepthIfPresent(targets.translucent, mainTarget);
        ip_copyDepthIfPresent(targets.itemEntity, mainTarget);
        ip_copyDepthIfPresent(targets.particles, mainTarget);
    }
    
    @Unique
    private static void ip_copyDepthIfPresent(@Nullable ResourceHandle<RenderTarget> target, RenderTarget source) {
        if (target != null) {
            target.get().copyDepthFrom(source);
        }
    }

    @WrapOperation(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;getTransparencyChain()Lnet/minecraft/client/renderer/PostChain;"
        )
    )
    private PostChain skipTransparencyChainDuringPortalRendering(
        LevelRenderer instance, Operation<PostChain> original
    ) {
        if (PortalRendering.isRendering()) {
            return null;
        }
        return original.call(instance);
    }
    
    @IPVanillaCopy
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderTranslucentFeatures()V",
            shift = At.Shift.AFTER
        )
    )
    private void onEndRenderingEntities(CallbackInfo ci, @Local PoseStack poseStack) {
        CrossPortalEntityRenderer.onEndRenderingEntitiesAndBlockEntities(poseStack);
    }
    
    @Inject(
        method = "renderLevel",
        at = @At("RETURN")
    )
    private void onFinishRenderLevel(CallbackInfo ci) {
        // make hand rendering normal
        MyGameRenderer.resetDiffuseLighting();
    }
    
    @WrapOperation(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderTranslucentParticles()V"
        )
    )
    private void ip_clipTranslucentParticles(
        FeatureRenderDispatcher instance, Operation<Void> original,
        @Local(argsOnly = true) Matrix4fc modelViewC
    ) {
        FrontClipping.updateInnerClipping(new Matrix4f(modelViewC));
        FrontClipping.isRenderingParticles = true;
        try {
            original.call(instance);
        }
        finally {
            FrontClipping.isRenderingParticles = false;
            FrontClipping.disableClipping();
        }
    }
    
    // A same-dimension portal view shares this renderer and its section meshes with the outer view.
    // Resorting for the portal camera would change translucent index data that the outer view still draws.
    @Inject(method = "scheduleTranslucentSectionResort", at = @At("HEAD"), cancellable = true)
    private void ip_skipResortForSameDimensionPortalView(Vec3 cameraPos, CallbackInfo ci) {
        if (WorldRenderInfo.isRendering() && level.dimension() == RenderStates.originalPlayerDimension) {
            ci.cancel();
        }
    }
    
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V"
        )
    )
    private void onBeforeRenderingLayer(CallbackInfo ci, @Local(argsOnly = true) Matrix4fc modelViewC) {
        Matrix4f modelView = new Matrix4f(modelViewC);
        if (PortalRendering.isRendering()) {
            FrontClipping.setupInnerClipping(
                PortalRendering.getActiveClippingPlane(),
                modelView,
                -FrontClipping.ADJUSTMENT
                // move the clipping plane a little back, to make world wrapping portal not z-fight
            );
            
            if (PortalRendering.isRenderingOddNumberOfMirrors()) {
                MyRenderHelper.applyMirrorFaceCulling();
            }
            
            if (IPGlobal.enableDepthClampForPortalRendering) {
                CHelper.enableDepthClamp();
            }
        }
        
        FrontClipping.isRenderingTerrain = true;
    }
    
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onAfterRenderingLayer(CallbackInfo ci) {
        FrontClipping.isRenderingTerrain = false;
        
        if (PortalRendering.isRendering()) {
            FrontClipping.disableClipping();
            MyRenderHelper.recoverFaceCulling();
            
            if (IPGlobal.enableDepthClampForPortalRendering) {
                CHelper.disableDepthClamp();
            }
        }
    }
    
    @Inject(
        method = "cullTerrain(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Z)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onSetupTerrainBegin(
        Camera camera, Frustum frustum, boolean spectator,
        CallbackInfo ci
    ) {
        if (WorldRenderInfo.isRendering()) {
            if (level.dimension() != RenderStates.originalPlayerDimension) {
                sectionRenderDispatcher.setCameraPosition(camera.position());
            }
        }
        
        if (ip_allowOverrideTerrainSetup()) {
            if (WorldRenderInfo.isRendering()) {
                Profiler.get().push("ip_terrain_setup");
                VisibleSectionDiscovery.discoverVisibleSections(
                    level, ((ImmPtlViewArea) viewArea),
                    camera,
                    new Frustum(frustum).offsetToFullyIncludeCameraCube(8),
                    visibleSections
                );
                Profiler.get().pop();
                
                ci.cancel();
            }
        }
    }
    
    private boolean ip_allowOverrideTerrainSetup() {
        return !SodiumInterface.invoker.isSodiumPresent()
            && !IrisInterface.invoker.isRenderingShadowMap();
    }
    
    @Inject(
        method = "cullTerrain(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Z)V",
        at = @At("RETURN"),
        cancellable = true
    )
    private void onSetupTerrainEnd(
        Camera camera, Frustum frustum, boolean spectator,
        CallbackInfo ci
    ) {
        if (!WorldRenderInfo.isRendering()) {
            if (ip_allowOverrideTerrainSetup()) {
                if (MyGameRenderer.vanillaTerrainSetupOverride > 0) {
                    MyGameRenderer.vanillaTerrainSetupOverride--;
                    
                    Profiler.get().push("ip_terrain_setup");
                    VisibleSectionDiscovery.discoverVisibleSections(
                        level, ((ImmPtlViewArea) viewArea),
                        camera,
                        new Frustum(frustum).offsetToFullyIncludeCameraCube(8),
                        visibleSections
                    );
                    Profiler.get().pop();
                }
                else if (IPGlobal.alwaysOverrideTerrainSetup) {
                    // debug
                    Profiler.get().push("ip_terrain_setup_debug");
                    VisibleSectionDiscovery.discoverVisibleSections(
                        level, ((ImmPtlViewArea) viewArea),
                        camera,
                        new Frustum(frustum).offsetToFullyIncludeCameraCube(8),
                        visibleSections
                    );
                    Profiler.get().pop();
                }
            }
        }
    }
    
    @WrapOperation(
        method = "lambda$renderLevel$0",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V"
        )
    )
    private void redirectClearing(
        CommandEncoder encoder, GpuTexture color, int clearColor, GpuTexture depth, double clearDepth,
        Operation<Void> original
    ) {
        if (!IPCGlobal.renderer.replaceFrameBufferClearing()) {
            original.call(encoder, color, clearColor, depth, clearDepth);
        }
    }
    
    // The always-on-top gizmos clear the depth of the main render target before drawing.
    // A portal view draws into the same render target as the outer view, so the clear would erase the outer depth.
    // The outer translucent rendering that follows would then draw over everything.
    @WrapOperation(
        method = "lambda$addLateDebugPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"
        )
    )
    private void ip_skipGizmoDepthClearInPortal(
        CommandEncoder encoder, GpuTexture depth, double clearDepth, Operation<Void> original
    ) {
        if (PortalRendering.isRendering()) {
            return;
        }
        original.call(encoder, depth, clearDepth);
    }
    
    @Redirect(
        method = "allChanged",
        at = @At(
            value = "NEW",
            target = "(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;Lnet/minecraft/world/level/Level;ILnet/minecraft/client/renderer/LevelRenderer;)Lnet/minecraft/client/renderer/ViewArea;"
        )
    )
    private ViewArea redirectConstructingBuildChunkStorage(
        SectionRenderDispatcher chunkBuilder_1,
        Level world_1,
        int int_1,
        LevelRenderer worldRenderer_1
    ) {
        if (IPCGlobal.useHackedChunkRenderDispatcher) {
            return new ImmPtlViewArea(
                chunkBuilder_1, world_1, int_1, worldRenderer_1
            );
        }
        else {
            return new ViewArea(
                chunkBuilder_1, world_1, int_1, worldRenderer_1
            );
        }
    }
    
    @Inject(
        method = "lambda$addWeatherPass$0",
        at = @At("HEAD")
    )
    private void beforeRenderingWeather(CallbackInfo ci) {
        if (PortalRendering.isRendering()) {
            FrontClipping.setupInnerClipping(
                PortalRendering.getActiveClippingPlane(),
                RenderSystem.getModelViewMatrix(), 0
            );
            RenderStates.isRenderingPortalWeather = true;
        }
    }
    
    @Inject(
        method = "lambda$addWeatherPass$0",
        at = @At("RETURN")
    )
    private void afterRenderingWeather(CallbackInfo ci) {
        if (PortalRendering.isRendering()) {
            FrontClipping.disableClipping();
            RenderStates.isRenderingPortalWeather = false;
        }
    }
    
    // sometimes we change renderDistance but we don't want to reload it
    @Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
    private void onReloadStarted(CallbackInfo ci) {
        if (WorldRenderInfo.isRendering()) {
            Helper.log("world renderer reloading cancelled during portal rendering");
            ci.cancel();
        }
    }
    
    //reload other world renderers when the main world renderer is reloaded
    @Inject(method = "allChanged", at = @At("TAIL"))
    private void onReloadFinished(CallbackInfo ci) {
        LevelRenderer this_ = (LevelRenderer) (Object) this;
        
        if (ClientWorldLoader.getIsCreatingClientWorld()) {
            return;
        }
        
        Validate.isTrue(Minecraft.getInstance().levelRenderer == this_);
        
        ClientWorldLoader._onWorldRendererReloaded();
    }
    
    @WrapOperation(
        method = {
            "addSkyPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
            "addSkyPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Matrix4fc;)V"
        },
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/framegraph/FramePass;executes(Ljava/lang/Runnable;)V"
        )
    )
    private void wrapAddSkyPassExecute(FramePass instance, Runnable runnable, Operation<Void> original) {
        original.call(instance, (Runnable) () -> {
            if (WorldRenderInfo.isRendering()) {
                if (!WorldRenderInfo.getTopRenderInfo().doRenderSky) {
                    if (!IrisInterface.invoker.isShaders()) {
                        // skip sky rendering (except for iris)
                        return;
                    }
                }
            }
            
            if (PortalRendering.isRenderingOddNumberOfMirrors()) {
                MyRenderHelper.applyMirrorFaceCulling();
            }
            
            runnable.run();
            
            MyRenderHelper.recoverFaceCulling();
        });
    }
    
//    // vanilla clears translucentFramebuffer even when transparencyShader is null
//    // it makes the framebuffer to be wrongly bound in fabulous mode
//    @Redirect(
//        method = "renderLevel",
//        at = @At(
//            value = "FIELD",
//            target = "Lnet/minecraft/client/renderer/LevelRenderer;translucentTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"
//        )
//    )
//    private RenderTarget redirectTranslucentFramebuffer(LevelRenderer this_) {
//        if (PortalRendering.isRendering()) {
//            return null;
//        }
//        else {
//            return translucentTarget;
//        }
//    }
    
    // if not in spectator mode, when the camera is in block chunk culling will cull chunks wrongly
    @ModifyVariable(
        method = "cullTerrain(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Z)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private boolean modifyIsSpectator(boolean value) {
        if (WorldRenderInfo.isRendering()) {
            return true;
        }
        return value;
    }
    
    /**
     * when rendering portal, it won't call {@link ViewArea#repositionCamera}
     * So {@link ViewArea#getRenderSectionAt} will return incorrect result
     */
    @Inject(
        method = "isSectionCompiledAndVisible",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onIsChunkCompiled(BlockPos blockPos, CallbackInfoReturnable<Boolean> cir) {
        if (PortalRendering.isRendering()) {
            if (!SodiumInterface.invoker.isSodiumPresent()) {
                if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                    cir.setReturnValue(ip_isChunkCompiled(immPtlViewArea, blockPos));
                }
            }
        }
    }
    
    private boolean ip_isChunkCompiled(ImmPtlViewArea immPtlViewArea, BlockPos blockPos) {
        SectionPos sectionPos = SectionPos.of(blockPos);
        var renderChunk = immPtlViewArea.rawGet(
            sectionPos.x(), sectionPos.y(), sectionPos.z()
        );
        
        return renderChunk != null
            && renderChunk.getSectionMesh() != CompiledSectionMesh.UNCOMPILED;
    }
    
    @WrapOperation(
        method = "extractVisibleEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
        )
    )
    private EntityRenderState ip_recordCollidedEntityState(
        LevelRenderer instance, Entity entity, float partialTick, Operation<EntityRenderState> original
    ) {
        EntityRenderState state = original.call(instance, entity, partialTick);
        CrossPortalEntityRenderer.onEntityExtracted(entity, state);
        return state;
    }
    
    // The submitted nodes are drawn later in one batch, and a batch has only one clipping plane.
    // So an entity that intersects a portal is drawn right away in a batch of its own.
    @WrapOperation(
        method = "submitEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"
        )
    )
    private void ip_submitEntityWithOuterClipping(
        EntityRenderDispatcher instance, EntityRenderState state, CameraRenderState camera,
        double x, double y, double z, PoseStack poseStack, SubmitNodeCollector output,
        Operation<Void> original
    ) {
        CrossPortalEntityRenderer.beforeSubmittingEntity(state);
        try {
            Portal clippingPortal = CrossPortalEntityRenderer.getOuterClippingPortal(state);
            if (clippingPortal == null) {
                original.call(instance, state, camera, x, y, z, poseStack, output);
                return;
            }
            
            IPSubmitNodePool.push(submitNodeStorage);
            try {
                original.call(instance, state, camera, x, y, z, poseStack, submitNodeStorage);
                
                // The clipping must not apply to geometry that is already buffered.
                renderBuffers.bufferSource().endBatch();
                CrossPortalEntityRenderer.setupOuterClipping(clippingPortal);
                featureRenderDispatcher.renderSolidFeatures();
                renderBuffers.bufferSource().endBatch();
                featureRenderDispatcher.renderTranslucentFeatures();
                renderBuffers.bufferSource().endBatch();
            }
            finally {
                CrossPortalEntityRenderer.clearOuterClipping();
                IPSubmitNodePool.pop(submitNodeStorage);
            }
        }
        finally {
            CrossPortalEntityRenderer.afterSubmittingEntity();
        }
    }
    
    @Override
    public EntityRenderDispatcher ip_getEntityRenderDispatcher() {
        return entityRenderDispatcher;
    }
    
    @Override
    public ViewArea ip_getBuiltChunkStorage() {
        return viewArea;
    }
    
    @Override
    public void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack,
        MultiBufferSource vertexConsumerProvider
    ) {
        // Entities are only submitted in vanilla, so the submitted nodes are drawn right away.
        // The nodes that the enclosing view has submitted are drawn later, so they must stay untouched.
        IPSubmitNodePool.push(submitNodeStorage);
        try {
            EntityRenderState state;
            IPEntityCullingCompat.beginForcedVisible();
            try {
                state = extractEntity(entity, partialTick);
            }
            finally {
                IPEntityCullingCompat.endForcedVisible();
            }
            entityRenderDispatcher.submit(
                state, levelRenderState.cameraRenderState,
                state.x - cameraX, state.y - cameraY, state.z - cameraZ,
                matrixStack, submitNodeStorage
            );
            featureRenderDispatcher.renderSolidFeatures();
            featureRenderDispatcher.renderTranslucentFeatures();
        }
        finally {
            IPSubmitNodePool.pop(submitNodeStorage);
        }
    }
    
    @Override
    @Nullable
    public AABB ip_measureEntityBounds(Entity entity, float partialTick) {
        // The entity is submitted at the origin, so the measured points stay precise far from the world origin.
        // The nodes that the enclosing view has submitted must stay untouched, and the scratch nodes are never drawn.
        IPSubmitNodePool.push(submitNodeStorage);
        EntityRenderBoundsRecorder.begin();
        try {
            EntityRenderState state;
            IPEntityCullingCompat.beginForcedVisible();
            try {
                state = extractEntity(entity, partialTick);
            }
            finally {
                IPEntityCullingCompat.endForcedVisible();
            }
            entityRenderDispatcher.submit(
                state, levelRenderState.cameraRenderState,
                0, 0, 0,
                new PoseStack(), submitNodeStorage
            );
            
            AABB relativeBounds = EntityRenderBoundsRecorder.end();
            return relativeBounds == null ? null : relativeBounds.move(state.x, state.y, state.z);
        }
        finally {
            EntityRenderBoundsRecorder.end();
            IPSubmitNodePool.pop(submitNodeStorage);
        }
    }
    
    @Override
    public RenderBuffers ip_getRenderBuffers() {
        return renderBuffers;
    }
    
    @Shadow
    @Final
    @Mutable
    private LevelRenderState levelRenderState;
    
    @Override
    public LevelRenderState ip_getLevelRenderState() {
        return levelRenderState;
    }
    
    @Override
    public void ip_setLevelRenderState(LevelRenderState state) {
        levelRenderState = state;
    }
    
    @Override
    public void ip_setRenderBuffers(RenderBuffers arg) {
        renderBuffers = arg;
    }
    
    @Override
    public Frustum portal_getFrustum() {
        return levelRenderState.cameraRenderState.cullFrustum;
    }
    
    @Override
    public void portal_setFrustum(Frustum arg) {
        levelRenderState.cameraRenderState.cullFrustum = arg;
    }
    
    @Override
    public void portal_fullyDispose() {
        // this is probably not needed in 1.21.3
    }
    
    @Override
    public void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg) {
        visibleSections = arg;
    }
    
    @Override
    public ObjectArrayList<SectionRenderDispatcher.RenderSection> portal_getChunkInfoList() {
        return visibleSections;
    }
}
