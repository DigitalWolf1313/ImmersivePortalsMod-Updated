package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.framegraph.FramePass;
import qouteall.imm_ptl.core.compat.IPEntityCullingCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.SubmitNodeCollection;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.ducks.IESubmitNodeStorage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.IPFeatureDispatcherPool;
import qouteall.imm_ptl.core.render.EntityRenderBoundsRecorder;
import qouteall.imm_ptl.core.render.IPSubmitNodePool;
import qouteall.imm_ptl.core.render.ImmPtlViewArea;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.OverlayRendering;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@SuppressWarnings("JavadocReference")
@Mixin(value = LevelRenderer.class)
public abstract class MixinLevelRenderer implements IEWorldRenderer {
    
    @Shadow
    @Final
    private EntityRenderDispatcher entityRenderDispatcher;
    
    @Shadow
    private ViewArea viewArea;
    
    @Shadow
    @Final
    private SubmitNodeStorage submitNodeStorage;
    
    @Shadow
    @Final
    @Mutable
    private FeatureRenderDispatcher featureRenderDispatcher;
    
    @Mutable
    @Shadow
    @Final
    private RenderBuffers renderBuffers;
    
    @Shadow
    @Final
    @Mutable
    private SimpleGizmoCollector renderThreadGizmos;
    
    @Shadow
    @Final
    @Mutable
    private LevelRenderState levelRenderState;
    
    @Shadow
    private @Nullable SectionRenderDispatcher sectionRenderDispatcher;
    
    @Shadow
    @Final
    @Mutable
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
    
    @Shadow
    @Final
    private LevelTargetBundle targets;
    
    @Override
    public SimpleGizmoCollector ip_getCollectedGizmos() {
        return renderThreadGizmos;
    }
    
    @Override
    public void ip_setCollectedGizmos(SimpleGizmoCollector collector) {
        renderThreadGizmos = collector;
    }
    
    private record SavedTargets(
        ResourceHandle<RenderTarget> main,
        ResourceHandle<RenderTarget> alwaysOnTopDepth,
        ResourceHandle<RenderTarget> depthBounds,
        ResourceHandle<RenderTarget> depthBoundsCulled,
        List<ResourceHandle<RenderTarget>> transmittance,
        ResourceHandle<RenderTarget> accumulate,
        ResourceHandle<RenderTarget> sky,
        ResourceHandle<RenderTarget> clouds,
        ResourceHandle<RenderTarget> waterMask,
        ResourceHandle<RenderTarget> entityOutline
    ) {}
    
    @Unique
    private ArrayDeque<SavedTargets> ip_savedTargets;
    
    // A portal view of the same dimension uses this level renderer inside the outer frame graph.
    // The target handles belong to the outer frame graph, so they are set aside while the inner one is built.
    // A stale handle would make the inner graph reference passes that only exist in the outer graph.
    @Inject(method = "render", at = @At("HEAD"))
    private void ip_saveOuterTargets(CallbackInfo ci) {
        if (ip_savedTargets == null) {
            ip_savedTargets = new ArrayDeque<>();
        }
        ip_savedTargets.push(new SavedTargets(
            targets.main, targets.alwaysOnTopDepth, targets.depthBounds, targets.depthBoundsCulled,
            new ArrayList<>(targets.transmittance), targets.accumulate,
            targets.sky, targets.clouds, targets.waterMask, targets.entityOutline
        ));
        targets.clear();
        targets.alwaysOnTopDepth = ResourceHandle.invalid();
        targets.depthBounds = ResourceHandle.invalid();
        targets.depthBoundsCulled = ResourceHandle.invalid();
        targets.accumulate = ResourceHandle.invalid();
        targets.sky = ResourceHandle.invalid();
        targets.clouds = ResourceHandle.invalid();
        targets.waterMask = ResourceHandle.invalid();
        for (int i = 0; i < targets.transmittance.size(); i++) {
            targets.transmittance.set(i, ResourceHandle.invalid());
        }
    }
    
    @Inject(method = "render", at = @At("RETURN"))
    private void ip_restoreOuterTargets(CallbackInfo ci) {
        SavedTargets saved = ip_savedTargets.pop();
        targets.main = saved.main();
        targets.alwaysOnTopDepth = saved.alwaysOnTopDepth();
        targets.depthBounds = saved.depthBounds();
        targets.depthBoundsCulled = saved.depthBoundsCulled();
        for (int i = 0; i < targets.transmittance.size(); i++) {
            targets.transmittance.set(i, saved.transmittance().get(i));
        }
        targets.accumulate = saved.accumulate();
        targets.sky = saved.sky();
        targets.clouds = saved.clouds();
        targets.waterMask = saved.waterMask();
        targets.entityOutline = saved.entityOutline();
        
        // The hand is drawn after the level, so the lighting must not stay in the state of a portal view.
        MyGameRenderer.resetDiffuseLighting();
    }
    
    @Unique
    private static Matrix4f ip_currentModelView() {
        return new Matrix4f(RenderSystem.getModelViewStack());
    }
    
    // Terrain is clipped and culled in its own way, so the clipping state of the entities is restored afterwards.
    @Unique
    private void ip_beginTerrainDraw() {
        if (PortalRendering.isRendering()) {
            FrontClipping.setupInnerClipping(
                PortalRendering.getActiveClippingPlane(),
                ip_currentModelView(),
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
    
    @Unique
    private void ip_endTerrainDraw() {
        FrontClipping.isRenderingTerrain = false;
        
        if (PortalRendering.isRendering()) {
            FrontClipping.disableClipping();
            MyRenderHelper.recoverFaceCulling();
            
            if (IPGlobal.enableDepthClampForPortalRendering) {
                CHelper.disableDepthClamp();
            }
        }
        
        ip_restoreEntityClipping();
    }
    
    @Unique
    private void ip_restoreEntityClipping() {
        if (CrossPortalEntityRenderer.isRenderingEntityNormally) {
            FrontClipping.updateInnerClipping(ip_currentModelView());
        }
    }
    
    @WrapOperation(
        method = {"executeSolid", "executeClassicTransparency"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;ZZ)V"
        )
    )
    private void ip_clipTerrainGroup(
        ChunkSectionsToRender instance, ChunkSectionLayerGroup group, RenderPass renderPass,
        GpuSampler sampler, GpuTextureView blockAtlas,
        ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures, boolean wireframe, boolean hasWaterMask,
        Operation<Void> original
    ) {
        ip_beginTerrainDraw();
        try {
            original.call(instance, group, renderPass, sampler, blockAtlas, improvedFogTextures, wireframe, hasWaterMask);
        }
        finally {
            ip_endTerrainDraw();
        }
    }
    
    @WrapOperation(
        method = "executeOit",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderLayers([Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;ZLnet/minecraft/client/renderer/oit/OitStage;Z)V"
        )
    )
    private void ip_clipTerrainOit(
        ChunkSectionsToRender instance, ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass renderPass,
        GpuTextureView blockAtlas, GpuTextureView lightmap, ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures,
        boolean wireframe, OitStage stage, boolean hasWaterMask,
        Operation<Void> original
    ) {
        ip_beginTerrainDraw();
        try {
            original.call(instance, layers, sampler, renderPass, blockAtlas, lightmap, improvedFogTextures, wireframe, stage, hasWaterMask);
        }
        finally {
            ip_endTerrainDraw();
        }
    }
    
    // The solid features are the first draws of the entities and block entities.
    // The entity clipping stays active until the main pass is finished.
    @WrapOperation(
        method = "executeSolid",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"
        )
    )
    private void ip_beginEntityDraws(
        FeatureRenderDispatcher.PreparedFrame instance, RenderPass renderPass, Operation<Void> original
    ) {
        CrossPortalEntityRenderer.onBeginRenderingEntitiesAndBlockEntities(ip_currentModelView());
        original.call(instance, renderPass);
    }
    
    // Rendering the portal views needs the encoder to have no open render pass.
    // So the render pass of the main pass is closed before and a new one is opened after.
    // The portal views draw into the same main render target and the depth buffer is kept.
    @WrapOperation(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V"
        )
    )
    private void ip_renderPortalsBeforeClassicTransparency(
        LevelRenderer instance, ChunkSectionsToRender sections, ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures,
        FeatureRenderDispatcher.PreparedFrame featureFrame,
        RenderPass renderPass, boolean hasWaterMask, Operation<Void> original,
        @Local(argsOnly = true) GpuBufferSlice terrainFog,
        @Local(name = "renderPass") RenderPass lambdaPass
    ) {
        renderPass.close();
        
        ip_renderPortalsBeforeTranslucent(terrainFog);
        
        // Iris wraps the same call, and the order of the two wrappers can differ between launches.
        // When this wrapper is the outer one and Iris has a shader pipeline, the pass is still the main pass of the lambda.
        // Iris then closes it and opens its own pass after drawing the hand, so a pass opened here would still be open.
        // Iris ignores the pass argument, so the closed pass is passed through.
        // Without a shader pipeline Iris does not touch the pass, which also happens when the pipeline failed to be created.
        // A new pass is opened here in that case.
        // When Iris is the outer one, the pass is the one Iris opened, and a new pass is opened here as usual.
        if (renderPass == lambdaPass
            && IrisInterface.invoker.isShaderPipeline(
            IrisInterface.invoker.getPipeline(instance))) {
            original.call(instance, sections, improvedFogTextures, featureFrame, renderPass, hasWaterMask);
            return;
        }
        
        RenderTarget mainTarget = targets.main.get();
        try (RenderPass newPass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(
                () -> "Main after portals",
                RenderPassLayouts.COLOR_DEPTH,
                mainTarget.getColorTextureView(),
                Optional.empty(),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
            )) {
            RenderSystem.bindDefaultUniforms(newPass);
            
            // The terrain pipelines bind the water mask sampler, but the default uniforms do not include it.
            newPass.setUniform(
                "WaterMaskSampler",
                targets.waterMask.get().getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
            );
            
            original.call(instance, sections, improvedFogTextures, featureFrame, newPass, hasWaterMask);
        }
    }
    
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOit(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Z)V"
        )
    )
    private void ip_renderPortalsBeforeOit(
        CallbackInfo ci, @Local(argsOnly = true) GpuBufferSlice terrainFog
    ) {
        ip_renderPortalsBeforeTranslucent(terrainFog);
    }
    
    @Unique
    private void ip_renderPortalsBeforeTranslucent(GpuBufferSlice terrainFog) {
        Matrix4f modelView = ip_currentModelView();
        
        // The portal views overwrite the Distant Horizons textures and uniforms that this view's LODs need.
        IPDistantHorizonsCompat.compositeLodsBeforePortalViews();
        
        ip_drawDeferredOuterClippedEntities();
        
        if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
            CrossPortalEntityRenderer.renderProjectionsEarly(new PoseStack());
        }
        
        IPCGlobal.renderer.onBeforeTranslucentRendering(modelView);
        
        RenderSystem.setShaderFog(terrainFog);
        
        MyGameRenderer.resetDiffuseLighting();
        
        FrontClipping.disableClipping();
        
        OverlayRendering.flushPendingOverlays();
        
        // The nested views reset the entity state, so it is set up again for the translucent entity draws.
        CrossPortalEntityRenderer.onBeginRenderingEntitiesAndBlockEntities(modelView);
        
        ip_ensureWeatherPrepared(weatherEffectRenderer, levelRenderState.weatherRenderState);
    }
    
    // This runs when no render pass is open, as the entity projections are drawn in render passes of their own.
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOutline(Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V"
        )
    )
    private void ip_endEntityDraws(CallbackInfo ci) {
        ip_drawDeferredOuterClippedEntities();
        
        // The draws apply the model view matrix themselves, so the pose must not contain it again.
        CrossPortalEntityRenderer.onEndRenderingEntitiesAndBlockEntities(new PoseStack());
    }
    
    // The weather vertex buffer is shared by every view that uses this renderer.
    // Its positions are relative to the camera of the latest prepare.
    // A same-dimension portal view prepares it with the portal camera while the outer view is still drawing.
    @Unique
    private WeatherRenderState ip_preparedWeatherState;
    
    @Unique
    private Vec3 ip_preparedWeatherCameraPos;
    
    @WrapOperation(
        method = "prepareTranslucents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;prepare(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/level/WeatherRenderState;)V"
        )
    )
    private void ip_trackPreparedWeather(
        WeatherEffectRenderer instance, Vec3 cameraPos, WeatherRenderState state, Operation<Void> original
    ) {
        original.call(instance, cameraPos, state);
        ip_preparedWeatherState = state;
        ip_preparedWeatherCameraPos = cameraPos;
    }
    
    @Shadow
    @Final
    private WeatherEffectRenderer weatherEffectRenderer;
    
    // Uploads the weather vertices again when a nested view has replaced them with its own camera's positions.
    // The upload needs the encoder to have no open render pass.
    @Unique
    private void ip_ensureWeatherPrepared(WeatherEffectRenderer renderer, WeatherRenderState state) {
        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;
        if (ip_preparedWeatherState != state || !cameraPos.equals(ip_preparedWeatherCameraPos)) {
            renderer.prepare(cameraPos, state);
            ip_preparedWeatherState = state;
            ip_preparedWeatherCameraPos = cameraPos;
        }
    }
    
    @WrapOperation(
        method = {"executeClassicTransparency", "executeOit"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/oit/OitStage;)V"
        )
    )
    private void ip_clipWeather(
        WeatherEffectRenderer instance, WeatherRenderState state, RenderPass renderPass, OitStage stage,
        Operation<Void> original
    ) {
        ip_beginWeatherDraw();
        try {
            original.call(instance, state, renderPass, stage);
        }
        finally {
            ip_endWeatherDraw();
        }
    }
    
    // Vanilla only resets the stored nodes when the storage's own flag changes.
    // Portal views leave that flag at false, so turning improved transparency off in the outer view does not reset them.
    // The outer view would then keep collections with the shared translucent phase, which classic execution draws once per alias.
    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeStorage;setUseImprovedTransparency(Z)V"
        )
    )
    private void ip_resetStaleSubmitCollections(
        SubmitNodeStorage instance, boolean useImprovedTransparency, Operation<Void> original
    ) {
        Int2ObjectAVLTreeMap<SubmitNodeCollection> submits = ((IESubmitNodeStorage) instance).ip_getSubmitsPerOrder();
        for (SubmitNodeCollection collection : submits.values()) {
            boolean sharedPhases = collection.shadows == collection.oitTranslucent;
            if (sharedPhases != useImprovedTransparency) {
                submits.clear();
                break;
            }
        }
        original.call(instance, useImprovedTransparency);
    }
    
    @Unique
    private void ip_beginWeatherDraw() {
        if (PortalRendering.isRendering()) {
            FrontClipping.setupInnerClipping(
                PortalRendering.getActiveClippingPlane(), ip_currentModelView(), 0
            );
            RenderStates.isRenderingPortalWeather = true;
        }
    }
    
    @Unique
    private void ip_endWeatherDraw() {
        if (PortalRendering.isRendering()) {
            FrontClipping.disableClipping();
            RenderStates.isRenderingPortalWeather = false;
        }
        ip_restoreEntityClipping();
    }
    
    // The always-on-top gizmos clear the depth of the main render target before drawing.
    // A portal view draws into the same render target as the outer view, so the clear would erase the outer depth.
    @Inject(method = "frameHasAlwaysOnTopGizmos", at = @At("RETURN"), cancellable = true)
    private void ip_noAlwaysOnTopGizmosInPortalView(CallbackInfoReturnable<Boolean> cir) {
        if (WorldRenderInfo.isRendering()) {
            cir.setReturnValue(false);
        }
    }
    
    // The main pass clears the target when it creates its render pass.
    // Renderers that clear the framebuffer on their own must not have it cleared again.
    @WrapOperation(
        method = "/lambda\\$addMainPass\\$\\d+/",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"
        )
    )
    private RenderPass redirectClearing(
        CommandEncoder encoder, Supplier<String> label, RenderPassLayout layout,
        GpuTextureView colorTexture, Optional<Vector4fc> clearColor,
        GpuTextureView depthTexture, OptionalDouble clearDepth,
        Operation<RenderPass> original
    ) {
        if (IPCGlobal.renderer.replaceFrameBufferClearing()) {
            return original.call(
                encoder, label, layout, colorTexture, Optional.empty(), depthTexture, OptionalDouble.empty()
            );
        }
        return original.call(
            encoder, label, layout, colorTexture, clearColor, depthTexture, clearDepth
        );
    }
    
    // A same-dimension portal view shares this renderer and its section meshes with the outer view.
    // Resorting for the portal camera would change translucent index data that the outer view still draws.
    @Inject(method = "scheduleTranslucentSectionResort", at = @At("HEAD"), cancellable = true)
    private void ip_skipResortForSameDimensionPortalView(Vec3 cameraPos, CallbackInfo ci) {
        ClientLevel level = Minecraft.getInstance().level;
        if (WorldRenderInfo.isRendering() && level.dimension() == RenderStates.originalPlayerDimension) {
            ci.cancel();
        }
    }
    
    @Redirect(
        method = "invalidateCompiledGeometry",
        at = @At(
            value = "NEW",
            target = "(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;IIIIILnet/minecraft/client/renderer/SectionOcclusionGraph;)Lnet/minecraft/client/renderer/ViewArea;"
        )
    )
    private ViewArea redirectConstructingBuildChunkStorage(
        SectionRenderDispatcher dispatcher, int minY, int maxY, int minSectionY, int maxSectionY,
        int renderDistance, SectionOcclusionGraph occlusionGraph
    ) {
        if (IPCGlobal.useHackedChunkRenderDispatcher) {
            return new ImmPtlViewArea(
                dispatcher, minY, maxY, minSectionY, maxSectionY, renderDistance, occlusionGraph
            );
        }
        else {
            return new ViewArea(
                dispatcher, minY, maxY, minSectionY, maxSectionY, renderDistance, occlusionGraph
            );
        }
    }
    
    @WrapOperation(
        method = "addSkyPass",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/framegraph/FramePass;executes(Ljava/lang/Runnable;)V"
        )
    )
    private void wrapAddSkyPassExecute(FramePass instance, Runnable runnable, Operation<Void> original) {
        original.call(instance, (Runnable) () -> {
            if (WorldRenderInfo.isRendering()) {
                if (!WorldRenderInfo.getTopRenderInfo().doRenderSky) {
                    // skip sky rendering
                    return;
                }
            }
            
            if (PortalRendering.isRenderingOddNumberOfMirrors()) {
                MyRenderHelper.applyMirrorFaceCulling();
            }
            
            runnable.run();
            
            MyRenderHelper.recoverFaceCulling();
        });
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
    private void onIsChunkCompiled(BlockPos blockPos, long chunkFadeDuration, CallbackInfoReturnable<Boolean> cir) {
        if (PortalRendering.isRendering()) {
            if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                cir.setReturnValue(ip_isChunkCompiled(immPtlViewArea, blockPos));
            }
        }
    }
    
    @Unique
    private boolean ip_isChunkCompiled(ImmPtlViewArea immPtlViewArea, BlockPos blockPos) {
        SectionPos sectionPos = SectionPos.of(blockPos);
        var renderChunk = immPtlViewArea.rawGet(
            sectionPos.x(), sectionPos.y(), sectionPos.z()
        );
        
        return renderChunk != null
            && renderChunk.getSectionMesh() != CompiledSectionMesh.UNCOMPILED;
    }
    
    // The submitted nodes are drawn later in one batch, and a batch has only one clipping plane.
    // So an entity that intersects a portal is submitted into a set of nodes of its own.
    // That set is drawn in the main pass, as the main render target is cleared after the entities are submitted.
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
            
            IESubmitNodeStorage ieStorage = (IESubmitNodeStorage) submitNodeStorage;
            Int2ObjectAVLTreeMap<SubmitNodeCollection> savedSubmits = ieStorage.ip_getSubmitsPerOrder();
            Int2ObjectAVLTreeMap<SubmitNodeCollection> ownSubmits = new Int2ObjectAVLTreeMap<>();
            ieStorage.ip_setSubmitsPerOrder(ownSubmits);
            try {
                original.call(instance, state, camera, x, y, z, poseStack, submitNodeStorage);
            }
            finally {
                ieStorage.ip_setSubmitsPerOrder(savedSubmits);
            }
            
            CrossPortalEntityRenderer.deferBatch(clippingPortal, ownSubmits);
        }
        finally {
            CrossPortalEntityRenderer.afterSubmittingEntity();
        }
    }
    
    // Draws the deferred entities with their outer clipping planes.
    // This needs no open render pass and the entity clipping flag to be set.
    @Unique
    private void ip_drawDeferredOuterClippedEntities() {
        IESubmitNodeStorage ieStorage = (IESubmitNodeStorage) submitNodeStorage;
        for (CrossPortalEntityRenderer.DeferredBatch batch : CrossPortalEntityRenderer.takeDeferredBatches()) {
            Int2ObjectAVLTreeMap<SubmitNodeCollection> savedSubmits = ieStorage.ip_getSubmitsPerOrder();
            ieStorage.ip_setSubmitsPerOrder(batch.submits());
            try {
                CrossPortalEntityRenderer.setupOuterClipping(batch.portal());
                ip_drawSubmittedNow();
            }
            finally {
                CrossPortalEntityRenderer.clearOuterClipping();
                batch.submits().clear();
                ieStorage.ip_setSubmitsPerOrder(savedSubmits);
            }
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
    
    // Draws the installed set of nodes right away in a render pass of its own.
    // The current clipping state applies to it.
    @Unique
    private void ip_drawSubmittedNow() {
        RenderTarget mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        // The frame of the enclosing view may still be open, so the nodes are drawn with a dispatcher of their own.
        FeatureRenderDispatcher dispatcher = IPFeatureDispatcherPool.acquireImmediate(featureRenderDispatcher, renderBuffers);
        try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(submitNodeStorage)) {
            try (RenderPass renderPass = RenderSystem.getDevice()
                .createCommandEncoder()
                .createRenderPass(
                    () -> "ip_immediate_features",
                    RenderPassLayouts.COLOR_DEPTH,
                    mainTarget.getColorTextureView(),
                    Optional.empty(),
                    mainTarget.getDepthTextureView(),
                    OptionalDouble.empty()
                )) {
                RenderSystem.bindDefaultUniforms(renderPass);
                if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
                    // With improved transparency every translucent phase is one shared phase object.
                    // The classic translucent executions would draw it once for each of them.
                    // A null stage draws the phase once, with the normal pipelines.
                    frame.executeSolid(renderPass);
                    frame.executeOit(null, renderPass);
                    frame.executeSeeThrough(renderPass);
                    frame.executeAlwaysOnTop(renderPass);
                }
                else {
                    FeatureRenderDispatcher.renderAllFeatures(renderPass, frame);
                }
            }
        }
        finally {
            IPFeatureDispatcherPool.releaseImmediate(dispatcher);
        }
    }
    
    @Override
    public void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack
    ) {
        // Entities are only submitted in vanilla, so the submitted nodes are drawn right away.
        // The nodes that the enclosing view has submitted are drawn later, so they must stay untouched.
        IPSubmitNodePool.push(submitNodeStorage);
        try {
            EntityRenderState state;
            IPEntityCullingCompat.beginForcedVisible();
            try {
                state = entityRenderDispatcher.extractEntity(entity, partialTick);
            }
            finally {
                IPEntityCullingCompat.endForcedVisible();
            }
            entityRenderDispatcher.submit(
                state, levelRenderState.cameraRenderState,
                state.x - cameraX, state.y - cameraY, state.z - cameraZ,
                matrixStack, submitNodeStorage
            );
            ip_drawSubmittedNow();
        }
        finally {
            IPSubmitNodePool.pop(submitNodeStorage);
        }
    }
    
    @Override
    public SubmitNodeStorage ip_getSubmitNodeStorage() {
        return submitNodeStorage;
    }
    
    @Override
    public FeatureRenderDispatcher ip_getFeatureRenderDispatcher() {
        return featureRenderDispatcher;
    }
    
    @Override
    public void ip_setFeatureRenderDispatcher(FeatureRenderDispatcher dispatcher) {
        featureRenderDispatcher = dispatcher;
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
                state = entityRenderDispatcher.extractEntity(entity, partialTick);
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
