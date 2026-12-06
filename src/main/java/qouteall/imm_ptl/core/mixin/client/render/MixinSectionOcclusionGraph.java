package qouteall.imm_ptl.core.mixin.client.render;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.SectionUploadGuard;

/**
 * A same-dimension portal view uses the occlusion graph of the outer view.
 * The portal view finds its visible sections by itself,
 * so it must not rebuild the graph for the portal camera or consume the frustum update flag of the outer view.
 */
@Mixin(SectionOcclusionGraph.class)
public abstract class MixinSectionOcclusionGraph {
    @Shadow
    public abstract void updateLoadedChunks(LongOpenHashSet added, LongOpenHashSet removed);
    
    @Shadow
    public abstract void updateEmptySections(LongOpenHashSet added, LongOpenHashSet removed);
    
    @Unique
    private static boolean ip_isSharedPortalView() {
        return SectionUploadGuard.isUploadBlocked(Minecraft.getInstance().levelRenderer);
    }
    
    // The chunk changes still have to be applied, because the extractor already took them from the chunk cache.
    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void ip_updateForSharedPortalView(
        CameraRenderState camera, int fov, ChunkLoadingRenderState chunkLoadingRenderState, CallbackInfo ci
    ) {
        if (ip_isSharedPortalView()) {
            updateLoadedChunks(chunkLoadingRenderState.addedLoadedChunks, chunkLoadingRenderState.removedLoadedChunks);
            updateEmptySections(chunkLoadingRenderState.addedEmptySections, chunkLoadingRenderState.removedEmptySections);
            ci.cancel();
        }
    }
    
    @Inject(method = "consumeFrustumUpdate", at = @At("HEAD"), cancellable = true)
    private void ip_keepFrustumUpdateForOuterView(CallbackInfoReturnable<Boolean> cir) {
        if (ip_isSharedPortalView()) {
            cir.setReturnValue(false);
        }
    }
}
