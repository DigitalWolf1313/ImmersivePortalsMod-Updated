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
import com.mojang.logging.LogUtils;
import org.lwjgl.opengl.GL31;
import org.slf4j.Logger;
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
    private static final Logger ip_LOGGER = LogUtils.getLogger();
    
    /**
     * The binding that programs outside the pipeline layouts get for the clipping block.
     * It stays clear of the bindings that Iris and Sodium give their own blocks.
     */
    @Unique
    private static final int FOREIGN_CLIPPING_UBO_BINDING = 15;
    
    @Unique
    private int ip_clippingUboBinding = -1;
    
    @Unique
    private boolean ip_clippingBlockResolved = false;
    
    // The uniform list only holds the blocks that the shaders use, in the order of their binding names.
    @Inject(
        method = "setupBindGroupLayouts",
        at = @At("RETURN")
    )
    private void ip_findClippingBlock(List<BindGroupLayout.UniformDescription> uniforms, CallbackInfo ci) {
        ip_clippingBlockResolved = true;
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
    
    /**
     * Iris cancels the bind group setup of its programs and Sodium lists its own layout,
     * so neither ever reaches the injection above.
     * The block is then looked up by name on the first draw and given a fixed binding.
     */
    @Override
    public int ip_getClippingUboBinding() {
        if (!ip_clippingBlockResolved) {
            ip_clippingBlockResolved = true;
            ip_resolveForeignClippingBlock();
        }
        return ip_clippingUboBinding;
    }
    
    @Unique
    private void ip_resolveForeignClippingBlock() {
        int blockIndex = GL31.glGetUniformBlockIndex(programId, FrontClipping.CLIPPING_BLOCK_NAME);
        if (blockIndex == GL31.GL_INVALID_INDEX) {
            return;
        }
        
        GL31.glUniformBlockBinding(programId, blockIndex, FOREIGN_CLIPPING_UBO_BINDING);
        ip_clippingUboBinding = FOREIGN_CLIPPING_UBO_BINDING;
        
        // TEMP debug logging.
        ip_LOGGER.info("Bound the clipping block of program {} ({}) to binding {}", programId, this, FOREIGN_CLIPPING_UBO_BINDING);
    }
    
    @Override
    public int ip_getProgramId() {
        return programId;
    }
}
