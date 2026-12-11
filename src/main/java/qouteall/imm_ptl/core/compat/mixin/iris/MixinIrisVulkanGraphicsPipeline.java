package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.vulkan.VulkanBindingState;
import net.irisshaders.iris.vulkan.VulkanGraphicsPipeline;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;

import java.nio.LongBuffer;

/**
 * Iris compiles and binds its own pipelines, so the Minecraft pipeline hooks never see them.
 * They need the dynamic front face too, otherwise mirrors cull the wrong faces with a shader pack.
 */
@Mixin(value = VulkanGraphicsPipeline.class, remap = false)
public class MixinIrisVulkanGraphicsPipeline {
    /**
     * The first create call of the constructor builds the full pipeline.
     * With pipeline libraries it has no dynamic state, and the library parts are handled in the shader library mixin.
     */
    @WrapOperation(
        method = "<init>(Lorg/lwjgl/vulkan/VkDevice;Lnet/irisshaders/iris/vulkan/VulkanSamplerHeap;Ljava/util/Map;[IILjava/util/List;Ljava/util/List;Ljava/util/BitSet;Lnet/irisshaders/iris/vulkan/VulkanGraphicsPipeline$WorldState;ILnet/irisshaders/iris/vulkan/VulkanGraphicsPipeline$ShaderLibrary;JZ)V",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK10;vkCreateGraphicsPipelines(Lorg/lwjgl/vulkan/VkDevice;JLorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I",
            ordinal = 0
        )
    )
    private static int ip_addDynamicFrontFace(
        VkDevice device, long pipelineCache, VkGraphicsPipelineCreateInfo.Buffer createInfo,
        VkAllocationCallbacks allocator, LongBuffer pipelines,
        Operation<Integer> original
    ) {
        IPVulkanFrontFace.onPipelineCompile(IPVulkanFrontFace.isDynamicEnabled(), createInfo);
        return original.call(device, pipelineCache, createInfo, allocator, pipelines);
    }
    
    /**
     * The front face is undefined after a pipeline bind, so it is set again after every bind.
     */
    @Inject(method = "bind", at = @At("TAIL"))
    private void ip_applyFrontFace(VkCommandBuffer commandBuffer, VulkanBindingState state, CallbackInfo ci) {
        IPVulkanFrontFace.apply(commandBuffer);
    }
}
