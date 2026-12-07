package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.IPBackend;

import java.util.Collection;

@Mixin(FrontendRenderPass.class)
public abstract class MixinFrontendRenderPass_Clipping {
    @Shadow
    private @Nullable FrontendRenderPipeline boundPipeline;
    
    @Unique
    private @Nullable GpuBufferSlice ip_boundClippingSlice;
    
    /**
     * Vulkan needs every uniform of the pipeline to be bound before a draw.
     * The OpenGL command encoder binds the clipping block by itself, see MixinGlCommandEncoder_Clipping.
     * The frontend keeps the uniforms of the pass and rebinds them when the pipeline changes.
     */
    @Inject(method = "validateDraw", at = @At("HEAD"))
    private void ip_bindClipping(
        Collection<String> dynamicUniforms, boolean dynamicVertexBuffer, boolean indexed, CallbackInfo ci
    ) {
        if (!IPBackend.isVulkan() || boundPipeline == null) {
            return;
        }
        
        if (!boundPipeline.uniformIndices().containsKey(FrontClipping.CLIPPING_BLOCK_NAME)) {
            return;
        }
        
        GpuBufferSlice slice = FrontClipping.getVulkanClippingSlice();
        if (slice != ip_boundClippingSlice) {
            ip_boundClippingSlice = slice;
            ((RenderPass) (Object) this).setUniform(FrontClipping.CLIPPING_BLOCK_NAME, slice);
        }
    }
}
