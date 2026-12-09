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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEVulkanGpuTextureView;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPipeline;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

@Mixin(VulkanRenderPass.class)
public abstract class MixinVulkanRenderPass_Stencil {
    @Shadow
    @Final
    private VkCommandBuffer commandBuffer;
    
    @Shadow
    protected VulkanRenderPipeline pipeline;
    
    /**
     * The reference and the compare mask are dynamic state, so they are set after every pipeline bind.
     */
    @Inject(method = "setPipeline", at = @At("TAIL"))
    private void ip_applyStencilState(BackendRenderPipeline newPipeline, CallbackInfo ci) {
        if (pipeline != null && ((IEVulkanRenderPipeline) (Object) pipeline).ip_hasStencilTest()) {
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
