package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
import qouteall.imm_ptl.core.ducks.IESectionUpdateTracker;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.ImmPtlViewArea;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import qouteall.imm_ptl.core.render.VisibleSectionDiscovery;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.Helper;

@Mixin(LevelExtractor.class)
public class MixinLevelExtractor implements IELevelExtractor {
    @Shadow
    @Final
    private LevelRenderer levelRenderer;
    
    // The extractor writes into this state, and the level renderer of the same view draws from it.
    // A portal view has a state of its own, so both must be switched together.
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
    
    @Shadow
    private @Nullable ClientLevel level;
    
    @Shadow
    private @Nullable SectionUpdateTracker sectionUpdateTracker;
    
    @Override
    public void ip_onChunkUnloaded(int chunkX, int chunkZ) {
        if (sectionUpdateTracker != null) {
            ((IESectionUpdateTracker) sectionUpdateTracker).ip_removeColumn(chunkX, chunkZ);
        }
    }
    
    // Whether the visible sections of the current extraction come from the portal section discovery.
    @Unique
    private boolean ip_overridingVisibleSections;
    
    // The render distance can differ from the extractor's one while a portal is rendered.
    // The reload is delayed until the outer view is rendered.
    @Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
    private void onReloadStarted(CallbackInfo ci) {
        if (WorldRenderInfo.isRendering()) {
            Helper.log("world renderer reloading cancelled during portal rendering");
            ci.cancel();
        }
    }
    
    // Reloading the main extractor also reloads the extractors of the other dimensions.
    @Inject(method = "allChanged", at = @At("TAIL"))
    private void onReloadFinished(CallbackInfo ci) {
        if (ClientWorldLoader.getIsCreatingClientWorld()) {
            return;
        }
        
        Validate.isTrue(Minecraft.getInstance().levelExtractor == (Object) this);
        
        ClientWorldLoader._onWorldRendererReloaded();
    }
    
    // The section updates and the block entities are extracted from the visible sections.
    // So the portal section discovery must run before them.
    @Inject(method = "extract", at = @At("HEAD"))
    private void ip_discoverVisibleSections(
        DeltaTracker deltaTracker, Camera camera, float worldPartialTicks, CallbackInfo ci
    ) {
        ip_overridingVisibleSections = false;
        
        if (level == null) {
            return;
        }
        
        if (SodiumInterface.invoker.isSodiumPresent() || IrisInterface.invoker.isRenderingShadowMap()) {
            return;
        }
        
        boolean shouldOverride;
        if (WorldRenderInfo.isRendering()) {
            shouldOverride = true;
        }
        else if (MyGameRenderer.vanillaTerrainSetupOverride > 0) {
            MyGameRenderer.vanillaTerrainSetupOverride--;
            shouldOverride = true;
        }
        else {
            shouldOverride = IPGlobal.alwaysOverrideTerrainSetup;
        }
        
        if (!shouldOverride) {
            return;
        }
        
        if (!(((IEWorldRenderer) levelRenderer).ip_getBuiltChunkStorage() instanceof ImmPtlViewArea viewArea)) {
            return;
        }
        
        ip_overridingVisibleSections = true;
        
        Profiler.get().push("ip_terrain_setup");
        VisibleSectionDiscovery.discoverVisibleSections(
            level, viewArea, camera,
            new Frustum(camera.getCullFrustum()).offsetToFullyIncludeCameraCube(8),
            levelRenderer.visibleSections()
        );
        Profiler.get().pop();
    }
    
    // The vanilla frustum update would replace the discovered sections.
    @Inject(method = "applyFrustum", at = @At("HEAD"), cancellable = true)
    private void ip_keepDiscoveredSections(Frustum frustum, CallbackInfo ci) {
        if (ip_overridingVisibleSections) {
            ci.cancel();
        }
    }
    
    @WrapOperation(
        method = "extractVisibleEntities",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
        )
    )
    private EntityRenderState ip_recordCollidedEntityState(
        LevelExtractor instance, Entity entity, float partialTick, Operation<EntityRenderState> original
    ) {
        EntityRenderState state = original.call(instance, entity, partialTick);
        CrossPortalEntityRenderer.onEntityExtracted(entity, state);
        return state;
    }
}
