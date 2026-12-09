package qouteall.imm_ptl.core.mixin.client.render.shader;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.ShaderCodeTransformation;

@Mixin(PipelineBuilder.class)
public class MixinCompiledShader {
    /**
     * Every pipeline loads the GLSL of its shaders here before it is compiled to SPIR-V.
     * The clipping transformation is applied to each shader at this point.
     */
    @WrapOperation(
        method = "loadShaderSource",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/ShaderSource;getShader(Lnet/minecraft/resources/Identifier;Lcom/mojang/renderpearl/api/pipeline/ShaderType;)Ljava/lang/String;"
        )
    )
    private static String ip_transformShaderSource(
        ShaderSource instance, Identifier id, ShaderType type, Operation<String> original
    ) {
        String code = original.call(instance, id, type);
        if (code == null) {
            return null;
        }
        return ShaderCodeTransformation.transform(type, id.toString(), code);
    }
}
