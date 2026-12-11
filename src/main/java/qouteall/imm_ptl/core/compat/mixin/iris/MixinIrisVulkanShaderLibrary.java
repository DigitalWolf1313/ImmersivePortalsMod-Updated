package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.vulkan.VulkanGraphicsPipeline;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;

import java.nio.LongBuffer;

/**
 * The pre-rasterization library holds the rasterization and the dynamic state of linked Iris pipelines.
 * Its dynamic state needs the front face, because the linked pipeline takes the dynamic state from its libraries.
 */
@Mixin(value = VulkanGraphicsPipeline.ShaderLibrary.class, remap = false)
public class MixinIrisVulkanShaderLibrary {
    @WrapOperation(
        method = "compile(Lorg/lwjgl/system/MemoryStack;Lorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;)J",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK10;vkCreateGraphicsPipelines(Lorg/lwjgl/vulkan/VkDevice;JLorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I"
        )
    )
    private int ip_addDynamicFrontFace(
        VkDevice device, long pipelineCache, VkGraphicsPipelineCreateInfo.Buffer createInfo,
        VkAllocationCallbacks allocator, LongBuffer pipelines,
        Operation<Integer> original
    ) {
        // Only the pre-rasterization library has a dynamic state, the other library parts are left unchanged.
        IPVulkanFrontFace.onPipelineCompile(IPVulkanFrontFace.isDynamicEnabled(), createInfo);
        return original.call(device, pipelineCache, createInfo, allocator, pipelines);
    }
}
