package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.SectionUploadGuard;

// Sodium overwrites prepareChunkRenders, so IPMixinPlugin does not apply this mixin when Sodium is loaded.
@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_VanillaUpload {
    // Uploading staged meshes frees and reallocates uber buffer regions that the outer view's draw lists still use.
    // A portal view sharing this renderer with an outer view leaves the upload to the outer view's next frame.
    @WrapOperation(
        method = "prepareChunkRenders",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;uploadGlobalGeomBuffersToGPU()V"
        ),
        require = 0
    )
    private void ip_skipUploadInSharedRendererView(SectionRenderDispatcher instance, Operation<Void> original) {
        if (SectionUploadGuard.isUploadBlocked((LevelRenderer) (Object) this)) {
            return;
        }
        original.call(instance);
    }
}
