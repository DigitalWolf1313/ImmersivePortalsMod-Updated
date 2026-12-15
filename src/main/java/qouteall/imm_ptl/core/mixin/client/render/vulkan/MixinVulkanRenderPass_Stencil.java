package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPass;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEVulkanGpuTextureView;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPass;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPipeline;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

@Mixin(VulkanRenderPass.class)
public abstract class MixinVulkanRenderPass_Stencil implements IEVulkanRenderPass {
    @Shadow
    @Final
    private VkCommandBuffer commandBuffer;
    
    @Shadow
    protected VulkanRenderPipeline pipeline;
    
    @Unique
    private boolean ip_hasStencil;
    
    @Override
    public void ip_setHasStencil(boolean hasStencil) {
        ip_hasStencil = hasStencil;
    }
    
    @Unique
    private long ip_getStencilPipeline() {
        return ((IEVulkanRenderPipeline) (Object) pipeline).ip_getStencilPipeline();
    }
    
    /**
     * A pass with a depth-stencil attachment needs the pipeline variant that was compiled for that format.
     */
    @ModifyArg(
        method = "setPipeline",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK12;vkCmdBindPipeline(Lorg/lwjgl/vulkan/VkCommandBuffer;IJ)V"
        ),
        index = 2
    )
    private long ip_selectStencilPipeline(long handle) {
        if (ip_hasStencil) {
            long stencilPipeline = ip_getStencilPipeline();
            if (stencilPipeline != 0L) {
                return stencilPipeline;
            }
        }
        return handle;
    }
    
    /**
     * The reference and the compare mask are dynamic state, so they are set after every pipeline bind.
     * NeoForge returns early after binding its stencil pipeline, so every return is injected into.
     */
    @Inject(method = "setPipeline", at = @At("RETURN"))
    private void ip_applyStencilState(BackendRenderPipeline newPipeline, CallbackInfo ci) {
        if (ip_hasStencil && ip_getStencilPipeline() != 0L) {
            VK12.vkCmdSetStencilCompareMask(commandBuffer, 3, IPVulkanStencil.getCompareMask());
            VK12.vkCmdSetStencilReference(commandBuffer, 3, IPVulkanStencil.getReference());
        }
    }
    
    /**
     * A depth-stencil texture is sampled through its depth-only view.
     * The OIT passes sample the main depth for the depth bounds of clouds and translucent objects.
     */
    @WrapOperation(
        method = "pushDescriptors",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanGpuTextureView;vkImageView()J"
        )
    )
    private long ip_sampleDepthOnly(VulkanGpuTextureView view, Operation<Long> original) {
        long depthView = ((IEVulkanGpuTextureView) (Object) view).ip_getDepthSampleView();
        return depthView != 0L ? depthView : original.call(view);
    }
}
