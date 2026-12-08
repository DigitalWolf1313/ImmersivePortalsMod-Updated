package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.sodium_compatibility.IESodiumRenderRegion;

import java.util.Collection;

@Mixin(value = RenderRegionManager.class, remap = false)
public class MixinSodiumRenderRegionManager {
    // Iris redirects the batch clearing calls inside this method to its own clearing,
    // so the hooks on the clearing methods of the region are never reached from here.
    // Without clearing the portal layers' batches, they keep drawing the previous mesh locations of re-uploaded sections.
    @Inject(
        method = "uploadResults(Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/Collection;Lnet/caffeinemc/mods/sodium/client/render/chunk/UniformBufferManager;)V",
        at = @At("HEAD")
    )
    private void ip_clearPortalBatchesBeforeUpload(
        RenderRegion region, Collection<BuilderTaskOutput> results, UniformBufferManager uniforms, CallbackInfo ci
    ) {
        ((IESodiumRenderRegion) region).ip_clearAllPortalBatches();
    }
}
