package qouteall.imm_ptl.core.mixin.client.render.shader;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.FrontClipping;

@Mixin(RenderPipeline.Builder.class)
public abstract class MixinRenderPipelineBuilder_Clipping {
    private static final BindGroupLayout ip_clippingLayout = BindGroupLayout.builder()
        .withUniform(FrontClipping.CLIPPING_BLOCK_NAME, UniformType.UNIFORM_BUFFER)
        .build();
    
    /**
     * The clipping block is added to every pipeline, as the pipelines are created before the shader transformation is loaded.
     * A pipeline uniform that no shader uses is ignored by the pipeline compiler.
     * The builder keeps its layouts in a set, so adding the same layout again changes nothing.
     */
    @Inject(method = "build", at = @At("HEAD"))
    private void ip_addClippingBlock(CallbackInfoReturnable<RenderPipeline> cir) {
        ((RenderPipeline.Builder) (Object) this).withBindGroupLayout(ip_clippingLayout);
    }
}
