package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import org.lwjgl.vulkan.VkImageSubresourceRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanGpuTexture.class)
public class MixinVulkanGpuTexture_Stencil {
    /**
     * The layout transition of an image with both depth and stencil aspects must name both aspects.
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
        @Local(argsOnly = true) GpuFormat format
    ) {
        boolean depthStencil = format.hasDepthAspect() && format.hasStencilAspect();
        return original.call(range, depthStencil ? 6 : aspectMask);
    }
}
