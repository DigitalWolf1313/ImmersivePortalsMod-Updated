package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.gui.components.debug.DebugFact;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Unique;
import qouteall.imm_ptl.core.ClientWorldLoader;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.render.FrustumCuller;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.Helper;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
public class MixinSodiumWorldRenderer {
    @Shadow
    private UniformBufferManager uniformBufferManager;
    
    @Shadow
    private FogParameters lastFogParameters;
    
    // The fog data that the current view extracted is the one the view is drawn with.
    // Sodium's own copy lags behind, because the fog renderer stores it before the view is switched.
    @Unique
    private static FogParameters ip_getFogOfCurrentView() {
        LevelRenderState state = ((IEWorldRenderer) Minecraft.getInstance().levelRenderer).ip_getLevelRenderState();
        FogData fog = state.cameraRenderState.fogData;
        if (fog == null) {
            return null;
        }
        
        return new FogParameters(
            fog.color.x, fog.color.y, fog.color.z, fog.color.w,
            fog.environmentalStart, fog.environmentalEnd,
            fog.renderDistanceStart, fog.renderDistanceEnd
        );
    }
    
    @ModifyVariable(method = "setupTerrain", at = @At("HEAD"), argsOnly = true)
    private FogParameters ip_useFogOfTheView(FogParameters original) {
        FogParameters viewFog = ip_getFogOfCurrentView();
        return viewFog != null ? viewFog : original;
    }
    
    @Unique
    private FogParameters ip_fogBeforeDraw = null;
    
    // The stored fog is replaced by whichever view was set up last, and the layers of the outer view are drawn after the portal views.
    // The fog is read again from the view that is being drawn, and the stored one is put back afterwards.
    // Putting it back keeps the change detection in setupTerrain comparing the same kind of values.
    @Inject(method = "drawChunkLayer", at = @At("HEAD"))
    private void ip_useFogOfTheDrawnView(CallbackInfo ci) {
        FogParameters viewFog = ip_getFogOfCurrentView();
        if (viewFog != null) {
            ip_fogBeforeDraw = lastFogParameters;
            lastFogParameters = viewFog;
        }
    }
    
    @Inject(method = "drawChunkLayer", at = @At("RETURN"))
    private void ip_restoreStoredFog(CallbackInfo ci) {
        if (ip_fogBeforeDraw != null) {
            lastFogParameters = ip_fogBeforeDraw;
            ip_fogBeforeDraw = null;
        }
    }
    
    // Sodium writes its terrain uniforms once per frame, and a portal view writes its own.
    // Writing them again here makes the later layers of the outer view use the outer matrices and fog.
    @Inject(method = "drawChunkLayer", at = @At("HEAD"))
    private void ip_refreshTerrainUniforms(CallbackInfo ci, @Local(argsOnly = true) ChunkSectionLayerGroup group) {
        if (WorldRenderInfo.isRendering() || RenderStates.portalsRenderedThisFrame > 0) {
            ((IESodiumUniformBufferManager) uniformBufferManager).ip_setHasUpdatedThisFrame(false);
        }
    }
    
    // Sodium fills the draw batches of the translucent layer once, before any portal view is rendered.
    // A portal view then clears the batches of the regions it touches, because the batches are shared by all views.
    // It also overwrites the renderer's per-pass draw flags.
    // Without filling them again, the cleared regions of the outer view draw no translucent geometry.
    @Inject(method = "drawChunkLayer", at = @At("HEAD"))
    private void ip_prepareTranslucentBatchesAgain(
        RenderPass pass, ChunkSectionLayerGroup group, ChunkRenderMatrices matrices,
        double x, double y, double z, @Nullable OitStage stage, boolean useWaterMask,
        CallbackInfo ci
    ) {
        if (group == ChunkSectionLayerGroup.TRANSLUCENT && RenderStates.portalsRenderedThisFrame > 0) {
            ((SodiumWorldRenderer) (Object) this).prepareChunkRendering(matrices, x, y, z);
        }
    }
    
    @Inject(
        method = "setupTerrain",
        at = @At("HEAD")
    )
    private void onUpdateChunks(
        CallbackInfo ci,
        @Local(argsOnly = true) Camera camera,
        @Local(argsOnly = true) Viewport viewport
    ) {
        SodiumInterface.frustumCuller = new FrustumCuller();
        Vec3 cameraPos = camera.position();
        SodiumInterface.frustumCuller.update(cameraPos.x, cameraPos.y, cameraPos.z);
    }
    
    @Unique
    private static boolean ip_endingOtherFrames = false;
    
    // Vanilla ends the frame only for the level renderer of the player's dimension.
    // The terrain uniform storage of the other dimensions would then never rotate its buffers.
    // It would keep growing and write into buffers that the GPU may still read.
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_endFrameOfOtherDimensions(CallbackInfo ci) {
        if (ip_endingOtherFrames) {
            return;
        }
        
        ip_endingOtherFrames = true;
        try {
            for (LevelRenderer levelRenderer : ClientWorldLoader.WORLD_RENDERER_MAP.values()) {
                SodiumWorldRenderer other = ((LevelRendererExtension) levelRenderer).sodium$getWorldRenderer();
                if (other != null && other != (Object) this) {
                    other.endFrame();
                }
            }
        }
        finally {
            ip_endingOtherFrames = false;
        }
    }
    
    @Inject(method = "getChunksDebugString", at = @At("RETURN"))
    private void addPortalSectionCount(BiConsumer<String, Consumer<DebugFact>> addFact, CallbackInfo ci) {
        addFact.accept("Portal Sections", fact -> fact.value(RenderStates.lastPortalSectionsRendered));
    }
}
