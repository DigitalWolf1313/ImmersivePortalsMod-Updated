package qouteall.imm_ptl.core.mixin.client.render.shader;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.Uniform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEShader;
import qouteall.imm_ptl.core.render.FrontClipping;

import java.util.List;

@Mixin(GlProgram.class)
public abstract class MixinShaderInstance implements IEShader {
    @Shadow
    @Final
    private int programId;
    
    @Shadow
    @Final
    private List<Uniform> uniforms;
    
    @Shadow
    public abstract Uniform getUniform(int index);
    
    @Unique
    private int ip_clippingUboBinding = -1;
    
    // The uniform list only holds the blocks that the shaders use, in the order of their binding names.
    @Inject(
        method = "setupBindGroupLayouts",
        at = @At("RETURN")
    )
    private void ip_findClippingBlock(List<BindGroupLayout.UniformDescription> uniforms, CallbackInfo ci) {
        ip_clippingUboBinding = -1;
        for (int i = 0; i < uniforms.size(); i++) {
            if (FrontClipping.CLIPPING_BLOCK_NAME.equals(uniforms.get(i).name())) {
                if (getUniform(i) instanceof Uniform.Ubo(int blockBinding)) {
                    ip_clippingUboBinding = blockBinding;
                    // The encoder binds every listed uniform from the values that the render pass has set.
                    // Nothing sets this one, so it is unlisted and bound by FrontClipping instead.
                    this.uniforms.set(i, null);
                }
                return;
            }
        }
    }
    
    @Override
    public int ip_getClippingUboBinding() {
        return ip_clippingUboBinding;
    }
    
    @Override
    public int ip_getProgramId() {
        return programId;
    }
}
