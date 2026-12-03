package qouteall.imm_ptl.core.compat.mixin.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Distant Horizons copies its LODs into Minecraft's color texture through its own framebuffer.
 * That framebuffer has no stencil attachment, so the portal renderer's stencil test would be skipped.
 * The stencil is attached for the duration of the copy so LODs only appear inside the portal view area.
 */
@Pseudo
@Mixin(
    targets = "com.seibel.distanthorizons.common.render.openGl.postProcessing.copy.GlDhCopyShader",
    remap = false
)
public abstract class MixinDistantHorizonsCopyShader {
    @WrapMethod(method = "renderToMcTexture", remap = false, require = 0)
    private void ip$respectPortalStencil(Operation<Void> original) {
        IPDistantHorizonsCompat.beforeLodCopy();
        try {
            original.call();
        }
        finally {
            IPDistantHorizonsCompat.afterLodCopy();
        }
    }
}
