package qouteall.imm_ptl.core.mixin.client.render.shader;

import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.render.ShaderCodeTransformation;

@Mixin(FrontendGpuDevice.class)
public class MixinCompiledShader {
    /**
     * The frontend compiles the GLSL of every pipeline from the shader source passed in here.
     * Wrapping the source applies the clipping transformation to each shader before it is compiled.
     */
    @ModifyVariable(
        method = "compilePipeline",
        at = @At("HEAD"),
        argsOnly = true
    )
    private ShaderSource ip_transformShaderSource(ShaderSource shaderSource) {
        return new ShaderSource() {
            @Override
            public @Nullable String getShader(Identifier id, ShaderType type) {
                String code = shaderSource.getShader(id, type);
                if (code == null) {
                    return null;
                }
                return ShaderCodeTransformation.transform(type, id.toString(), code);
            }
            
            @Override
            public ShaderSource.CachedIncludeSource getInclude(Identifier id) {
                return shaderSource.getInclude(id);
            }
            
            @Override
            public void close() {
                shaderSource.close();
            }
        };
    }
}
