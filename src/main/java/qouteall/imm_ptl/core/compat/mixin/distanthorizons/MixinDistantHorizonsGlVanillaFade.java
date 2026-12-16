package qouteall.imm_ptl.core.compat.mixin.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.seibel.distanthorizons.core.render.RenderParam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;

/**
 * Keeps the vanilla fade of the OpenGL backend inside the portal view area.
 */
@Pseudo
@Mixin(
    targets = {
        "com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader",
        "com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader_neoforge"
    },
    remap = false
)
public abstract class MixinDistantHorizonsGlVanillaFade {
    @WrapMethod(method = "onRender", remap = false, require = 0)
    private void ip$respectPortalStencil(RenderParam renderParams, Operation<Void> original) {
        IPDistantHorizonsCompat.beforeVanillaFade();
        try {
            original.call(renderParams);
        }
        finally {
            IPDistantHorizonsCompat.afterVanillaFade();
        }
    }
}
