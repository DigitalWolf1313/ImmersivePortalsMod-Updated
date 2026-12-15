package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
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
    private static final String IRIS_RENDER_PIPELINE_CLASS = "net.irisshaders.iris.pipeline.IrisRenderPipeline";
    
    @Unique
    private static @Nullable GpuDevice ip_placeholderDevice;
    
    @Unique
    private static @Nullable GpuBufferSlice ip_placeholderSlice;
    
    @Unique
    private @Nullable GpuBufferSlice ip_boundClippingSlice;
    
    /**
     * The frontend validation requires every uniform that the pipeline declares to be bound before a draw.
     * Vulkan and Iris pipelines get the real clipping slice.
     * The OpenGL command encoder binds the real clipping block by itself in MixinGlCommandEncoder_Clipping,
     * after it has bound the uniforms of the pass.
     * So an OpenGL pipeline only gets a placeholder slice that satisfies the validation.
     * Iris requires the clipping block among the uniforms of the pass, and the frontend pipeline copy that Iris makes does not list it.
     * The frontend keeps the uniforms of the pass and rebinds them when the pipeline changes.
     */
    @Inject(method = "validateDraw", at = @At("HEAD"))
    private void ip_bindClipping(
        Collection<String> dynamicUniforms, boolean dynamicVertexBuffer, boolean indexed, CallbackInfo ci
    ) {
        if (boundPipeline == null) {
            return;
        }
        
        boolean declared = ip_declaresClipping(boundPipeline);
        boolean isIrisPipeline = boundPipeline.backendRenderPipeline().getClass().getName()
            .equals(IRIS_RENDER_PIPELINE_CLASS);
        if (!declared && !isIrisPipeline) {
            return;
        }
        
        GpuBufferSlice slice = IPBackend.isVulkan() || isIrisPipeline
            ? FrontClipping.getVulkanClippingSlice()
            : ip_getPlaceholderSlice();
        if (slice == null) {
            return;
        }
        
        if (slice != ip_boundClippingSlice) {
            ip_boundClippingSlice = slice;
            ((RenderPass) (Object) this).setUniform(FrontClipping.CLIPPING_BLOCK_NAME, slice);
        }
    }
    
    /**
     * The uniform indices only list the uniforms that the compiled shaders use.
     * The validation walks the uniforms of all the layouts of the pipeline instead.
     */
    @Unique
    private static boolean ip_declaresClipping(FrontendRenderPipeline pipeline) {
        for (BindGroupLayout.UniformDescription uniform : pipeline.uniforms()) {
            if (uniform.name().equals(FrontClipping.CLIPPING_BLOCK_NAME)) {
                return true;
            }
        }
        return false;
    }
    
    @Unique
    private static @Nullable GpuBufferSlice ip_getPlaceholderSlice() {
        GpuDevice device = RenderSystem.tryGetDevice();
        if (device == null) {
            return null;
        }
        
        GpuBufferSlice slice = ip_placeholderSlice;
        if (slice == null || ip_placeholderDevice != device || slice.buffer().isClosed()) {
            GpuBuffer buffer = device.createBuffer(
                () -> "Immersive Portals clipping placeholder",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32L
            );
            slice = buffer.slice();
            ip_placeholderSlice = slice;
            ip_placeholderDevice = device;
        }
        return slice;
    }
}