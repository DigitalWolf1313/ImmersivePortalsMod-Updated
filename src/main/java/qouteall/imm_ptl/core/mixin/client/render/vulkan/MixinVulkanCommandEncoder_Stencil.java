package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkClearDepthStencilValue;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkRenderingAttachmentInfo;
import org.lwjgl.vulkan.VkRenderingInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPass;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

@Mixin(VulkanCommandEncoder.class)
public class MixinVulkanCommandEncoder_Stencil {
    private static final String CREATE_RENDER_PASS =
        "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)" +
            "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;";
    
    /**
     * Dynamic rendering only writes the stencil when the pass has a stencil attachment.
     * The stencil is loaded unless {@link IPVulkanStencil#clearStencil} asked for a clear.
     */
    @WrapOperation(
        method = CREATE_RENDER_PASS,
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkRenderingInfo;pDepthAttachment(Lorg/lwjgl/vulkan/VkRenderingAttachmentInfo;)Lorg/lwjgl/vulkan/VkRenderingInfo;"
        )
    )
    private VkRenderingInfo ip_addStencilAttachment(
        VkRenderingInfo renderingInfo, VkRenderingAttachmentInfo depthInfo,
        Operation<VkRenderingInfo> original,
        @Local(argsOnly = true) RenderPassDescriptor descriptor,
        @Local MemoryStack stack
    ) {
        VkRenderingInfo result = original.call(renderingInfo, depthInfo);
        
        if (descriptor.depthAttachment().textureView().texture().getFormat().hasStencilAspect()) {
            VkRenderingAttachmentInfo stencilInfo = VkRenderingAttachmentInfo.calloc(stack).sType$Default();
            stencilInfo.imageView(depthInfo.imageView());
            stencilInfo.imageLayout(1);
            stencilInfo.storeOp(0);
            
            if (IPVulkanStencil.clearStencilNextPass) {
                VkClearDepthStencilValue clearValue = VkClearDepthStencilValue.calloc(stack).depth(0.0F).stencil(0);
                stencilInfo.loadOp(1);
                stencilInfo.clearValue(VkClearValue.calloc(stack).depthStencil(clearValue));
            }
            else {
                stencilInfo.loadOp(0);
            }
            
            renderingInfo.pStencilAttachment(stencilInfo);
        }
        
        return result;
    }
    
    @Inject(method = CREATE_RENDER_PASS, at = @At("RETURN"))
    private void ip_markStencilPass(
        RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPassBackend> cir
    ) {
        RenderPassDescriptor.Attachment<?> depth = descriptor.depthAttachment();
        if (depth != null && depth.textureView().texture().getFormat().hasStencilAspect()) {
            ((IEVulkanRenderPass) (Object) cir.getReturnValue()).ip_setHasStencil(true);
        }
    }
}
