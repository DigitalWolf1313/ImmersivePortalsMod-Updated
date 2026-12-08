package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEVulkanDevice;
import qouteall.imm_ptl.core.ducks.IEVulkanRenderPipeline;
import qouteall.imm_ptl.core.render.IPVulkanDepthClamp;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

import java.nio.LongBuffer;

@Mixin(VulkanRenderPipeline.class)
public abstract class MixinVulkanRenderPipeline_Stencil implements IEVulkanRenderPipeline {
    @Shadow
    @Final
    private VulkanDevice device;
    
    @Unique
    private long ip_stencilPipeline;
    
    @Override
    public long ip_getStencilPipeline() {
        return ip_stencilPipeline;
    }
    
    @Override
    public void ip_setStencilPipeline(long handle) {
        ip_stencilPipeline = handle;
    }
    
    /**
     * The first compile call is the pipeline for passes with a depth attachment.
     * Its create info is reused to compile the variant for a depth-stencil attachment.
     */
    @WrapOperation(
        method = "compile",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK12;vkCreateGraphicsPipelines(Lorg/lwjgl/vulkan/VkDevice;JLorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I",
            ordinal = 0
        )
    )
    private static int ip_compileStencilVariant(
        VkDevice vkDevice, long pipelineCache, VkGraphicsPipelineCreateInfo.Buffer createInfo,
        VkAllocationCallbacks allocator, LongBuffer pipelines,
        Operation<Integer> original,
        @Local(argsOnly = true) BackendRenderPipeline.CreateInfo pipelineCreateInfo,
        @Local(argsOnly = true) VulkanDevice compileDevice
    ) {
        IPVulkanStencil.takePendingStencilPipeline();
        
        // The stencil variant reuses this create info, so it is clamped too.
        if (IPVulkanDepthClamp.shouldClamp(pipelineCreateInfo.name())
            && ((IEVulkanDevice) (Object) compileDevice).ip_isDepthClampEnabled()
        ) {
            createInfo.pRasterizationState().depthClampEnable(true);
        }
        
        // The stencil variant and the pipeline without depth reuse this create info.
        IPVulkanFrontFace.onPipelineCompile(
            ((IEVulkanDevice) (Object) compileDevice).ip_isDynamicFrontFaceEnabled(), createInfo
        );
        
        int result = original.call(vkDevice, pipelineCache, createInfo, allocator, pipelines);
        if (result == 0 && IPVulkanStencil.supportsDepthStencilFormat(vkDevice)) {
            IPVulkanStencil.buildStencilVariant(vkDevice, pipelineCache, createInfo, allocator, pipelineCreateInfo.name());
        }
        return result;
    }
    
    @Inject(method = "compile", at = @At("RETURN"))
    private static void ip_attachStencilVariant(
        VulkanDevice device, BackendRenderPipeline.CreateInfo pipelineCreateInfo,
        CallbackInfoReturnable<VulkanRenderPipeline> cir
    ) {
        long handle = IPVulkanStencil.takePendingStencilPipeline();
        if (handle != 0L) {
            ((IEVulkanRenderPipeline) (Object) cir.getReturnValue()).ip_setStencilPipeline(handle);
        }
    }
    
    @Inject(method = "destroy", at = @At("HEAD"))
    private void ip_destroyStencilVariant(CallbackInfo ci) {
        if (ip_stencilPipeline != 0L) {
            VK12.vkDestroyPipeline(device.vkDevice(), ip_stencilPipeline, null);
            ip_stencilPipeline = 0L;
        }
    }
}
