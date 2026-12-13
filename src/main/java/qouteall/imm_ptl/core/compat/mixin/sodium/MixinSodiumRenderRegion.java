package qouteall.imm_ptl.core.compat.mixin.sodium;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.q_misc_util.Helper;


@Mixin(value = RenderRegion.class, remap = false)
public class MixinSodiumRenderRegion {

    @Unique
    private @Nullable ObjectArrayList<ChunkRenderList> chunkRenderListsForPortalRendering = null;

    /**
     * iPortals renders the same world multiple times within a frame:
     * 1. render solid geometry
     * 2. recursively render portals (advancing Sodium's frame state)
     * 3. render transparent geometry
     *
     * For same-world portals, the recursive render advances the frame counter before
     * the outer world's transparent pass finishes. Sodium then rebuilds its per-frame
     * region state (the ChunkRenderList), invalidating the state
     * still needed by the outer render. Store separate instances for each portal
     * rendering layer so recursive renders cannot interfere with each other.
     */
    @Inject(method = "getRenderList", at = @At("HEAD"), cancellable = true)
    private void onGetRenderList(CallbackInfoReturnable<ChunkRenderList> cir) {
        if (!PortalRendering.isRendering()) {
            return;
        }

        RenderRegion this_ = (RenderRegion) (Object) this;

        if (chunkRenderListsForPortalRendering == null) {
            chunkRenderListsForPortalRendering = new ObjectArrayList<>();
        }

        int index = PortalRendering.getPortalLayer() - 1;

        cir.setReturnValue(Helper.arrayListComputeIfAbsent(
            chunkRenderListsForPortalRendering,
            index,
            () -> new ChunkRenderList(this_)
        ));
    }

    @Inject(method = "delete", at = @At("HEAD"))
    private void onDelete(CommandList commandList, CallbackInfo ci) {
        chunkRenderListsForPortalRendering = null;
    }
}
