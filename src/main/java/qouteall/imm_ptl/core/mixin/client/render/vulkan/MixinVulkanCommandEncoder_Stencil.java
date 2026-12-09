package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkClearDepthStencilValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkImageSubresourceRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.ducks.IEVulkanCommandEncoder;

@Mixin(VulkanCommandEncoder.class)
public abstract class MixinVulkanCommandEncoder_Stencil implements IEVulkanCommandEncoder {
    private static final int IMAGE_LAYOUT_GENERAL = 1;
    private static final int ASPECT_STENCIL = 4;
    
    @Shadow
    protected abstract VkCommandBuffer commandBuffer();
    
    @Override
    public void ip_clearStencil(GpuTexture depthStencilTexture) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkClearDepthStencilValue clearValue = VkClearDepthStencilValue.calloc(stack).depth(0.0F).stencil(0);
            
            VkImageSubresourceRange range = VkImageSubresourceRange.calloc(stack);
            range.aspectMask(ASPECT_STENCIL);
            range.baseMipLevel(0);
            range.levelCount(1);
            range.baseArrayLayer(0);
            range.layerCount(1);
            
            VK12.vkCmdClearDepthStencilImage(
                commandBuffer(), ((VulkanGpuTexture) depthStencilTexture).vkImage(),
                IMAGE_LAYOUT_GENERAL, clearValue, range
            );
            VulkanCommandEncoder.memoryBarrier(commandBuffer(), stack);
        }
    }
}
