package qouteall.imm_ptl.core.mixin.client.render.shader;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.Uniform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.opengl.GL31;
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
    private Int2ReferenceMap<Uniform> uniforms;
    
    @Shadow
    public abstract Uniform getUniform(int binding);
    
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
    
    // The uniform map only holds the blocks that the shaders use.
    @Inject(
        method = "setupBindGroupLayouts",
        at = @At("RETURN")
    )
    private void ip_findClippingBlock(
        GlStateManager stateManager,
        List<CompiledRenderPipeline.CreateInfo.Uniform> descriptions,
        CallbackInfo ci
    ) {
        ip_clippingBlockResolved = true;
        ip_clippingUboBinding = -1;
        for (CompiledRenderPipeline.CreateInfo.Uniform description : descriptions) {
            if (FrontClipping.CLIPPING_BLOCK_NAME.equals(description.name())) {
                if (getUniform(description.binding()) instanceof Uniform.Ubo(int blockBinding)) {
                    ip_clippingUboBinding = blockBinding;
                    // The encoder binds every listed uniform from the values that the render pass has set.
                    // Nothing sets this one, so it is unlisted and bound by FrontClipping instead.
                    this.uniforms.remove(description.binding());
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
    }
    
    @Override
    public int ip_getProgramId() {
        return programId;
    }
}
