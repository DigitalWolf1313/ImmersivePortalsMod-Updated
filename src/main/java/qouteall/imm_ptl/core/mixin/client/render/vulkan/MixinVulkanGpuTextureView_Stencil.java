package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkImageSubresourceRange;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEVulkanGpuTextureView;

import java.nio.LongBuffer;

@Mixin(VulkanGpuTextureView.class)
public class MixinVulkanGpuTextureView_Stencil implements IEVulkanGpuTextureView {
    private static final int FORMAT_D32_SFLOAT_S8_UINT = 130;
    
    @Shadow
    @Final
    private VulkanDevice device;
    
    @Unique
    private long ip_depthSampleView;
    
    @Override
    public long ip_getDepthSampleView() {
        return ip_depthSampleView;
    }
    
    /**
     * A view that is used as a depth-stencil attachment must include the stencil aspect.
     * A shader can only sample a view with a single aspect, so a second depth-only view is created for sampling.
     */
    @WrapOperation(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkImageSubresourceRange;aspectMask(I)Lorg/lwjgl/vulkan/VkImageSubresourceRange;"
        )
    )
    private VkImageSubresourceRange ip_includeStencilAspect(
        VkImageSubresourceRange range, int aspectMask,
        Operation<VkImageSubresourceRange> original,
        @Local(argsOnly = true) VulkanGpuTexture texture
    ) {
        GpuFormat format = texture.getFormat();
        boolean depthStencil = format.hasDepthAspect() && format.hasStencilAspect();
        return original.call(range, depthStencil ? 6 : aspectMask);
    }
    
    @Inject(method = "<init>", at = @At("TAIL"))
    private void ip_createDepthSampleView(
        VulkanDevice device, VulkanGpuTexture texture, int baseMipLevel, int mipLevels, CallbackInfo ci
    ) {
        GpuFormat format = texture.getFormat();
        if (!(format.hasDepthAspect() && format.hasStencilAspect())) {
            return;
        }
        
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageViewCreateInfo createInfo = VkImageViewCreateInfo.calloc(stack).sType$Default();
            createInfo.image(texture.vkImage());
            createInfo.viewType(1);
            createInfo.format(FORMAT_D32_SFLOAT_S8_UINT);
            
            VkImageSubresourceRange range = createInfo.subresourceRange();
            range.aspectMask(2);
            range.baseMipLevel(baseMipLevel);
            range.levelCount(mipLevels);
            range.baseArrayLayer(0);
            range.layerCount(1);
            
            LongBuffer handle = stack.callocLong(1);
            if (VK12.vkCreateImageView(device.vkDevice(), createInfo, null, handle) == 0) {
                ip_depthSampleView = handle.get(0);
            }
        }
    }
    
    @Inject(method = "destroy", at = @At("HEAD"))
    private void ip_destroyDepthSampleView(CallbackInfo ci) {
        if (ip_depthSampleView != 0L) {
            VK12.vkDestroyImageView(device.vkDevice(), ip_depthSampleView, null);
            ip_depthSampleView = 0L;
        }
    }
}
