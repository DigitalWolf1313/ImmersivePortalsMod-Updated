package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEVulkanDevice;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPipeline;
import qouteall.imm_ptl.core.render.IPVulkanDepthClamp;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

import java.nio.LongBuffer;

@Mixin(VulkanRenderPipeline.class)
public abstract class MixinVulkanRenderPipeline_Stencil implements IEVulkanRenderPipeline {
    @Unique
    private boolean ip_hasStencilTest;
    
    @Override
    public boolean ip_hasStencilTest() {
        return ip_hasStencilTest;
    }
    
    @Override
    public void ip_setHasStencilTest(boolean hasStencilTest) {
        ip_hasStencilTest = hasStencilTest;
    }
    
    /**
     * Changes the create info of the pipeline right before it is compiled.
     * Portal surface pipelines get depth clamp.
     * Every pipeline gets the dynamic front face.
     * Pipelines for a depth-stencil attachment get the stencil test.
     */
    @WrapOperation(
        method = "compile",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK12;vkCreateGraphicsPipelines(Lorg/lwjgl/vulkan/VkDevice;JLorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I"
        )
    )
    private static int ip_adjustPipelineState(
        VkDevice vkDevice, long pipelineCache, VkGraphicsPipelineCreateInfo.Buffer createInfo,
        VkAllocationCallbacks allocator, LongBuffer pipelines,
        Operation<Integer> original,
        @Local(argsOnly = true) CompiledRenderPipeline.CreateInfo pipelineCreateInfo,
        @Local(argsOnly = true) VulkanDevice compileDevice
    ) {
        IEVulkanDevice ipDevice = (IEVulkanDevice) (Object) compileDevice;
        String pipelineName = pipelineCreateInfo.name();
        
        if (IPVulkanDepthClamp.shouldClamp(pipelineName) && ipDevice.ip_isDepthClampEnabled()) {
            createInfo.pRasterizationState().depthClampEnable(true);
        }
        
        IPVulkanFrontFace.onPipelineCompile(ipDevice.ip_isDynamicFrontFaceEnabled(), createInfo);
        
        if (IPVulkanStencil.addsStencilTest(pipelineCreateInfo)) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IPVulkanStencil.enableStencilTest(createInfo, pipelineName, stack);
                return original.call(vkDevice, pipelineCache, createInfo, allocator, pipelines);
            }
        }
        
        return original.call(vkDevice, pipelineCache, createInfo, allocator, pipelines);
    }
    
    @Inject(method = "compile", at = @At("RETURN"))
    private static void ip_markStencilPipeline(
        VulkanDevice device, CompiledRenderPipeline.CreateInfo pipelineCreateInfo,
        CallbackInfoReturnable<VulkanRenderPipeline> cir
    ) {
        if (IPVulkanStencil.addsStencilTest(pipelineCreateInfo)) {
            ((IEVulkanRenderPipeline) (Object) cir.getReturnValue()).ip_setHasStencilTest(true);
        }
    }
}
