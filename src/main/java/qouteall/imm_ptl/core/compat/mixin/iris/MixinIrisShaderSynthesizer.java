package qouteall.imm_ptl.core.compat.mixin.iris;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pipeline.fallback.ShaderSynthesizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.ShaderCodeTransformation;

/**
 * Iris builds its fallback programs from synthesized source and links them directly.
 * They never pass through the transform patcher, so the clipping code is added here.
 */
@Pseudo
@Mixin(value = ShaderSynthesizer.class, remap = false)
public class MixinIrisShaderSynthesizer {
    @Inject(
        method = "vsh",
        at = @At("RETURN"),
        cancellable = true
    )
    private static void onVsh(
        boolean hasChunkOffset, ShaderAttributeInputs inputs, FogMode fogMode,
        boolean entityLighting, boolean isLeash,
        CallbackInfoReturnable<String> cir
    ) {
        cir.setReturnValue(ShaderCodeTransformation.transform(
            ShaderType.VERTEX, "iris_fallback", cir.getReturnValue()
        ));
    }
}
