package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPass;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;

@Mixin(VulkanRenderPass.class)
public class MixinVulkanRenderPass_FrontFace {
    @Shadow
    @Final
    private VkCommandBuffer commandBuffer;
    
    // The method returns early after binding the stencil pipeline, so every return is injected into.
    @Inject(method = "setPipeline", at = @At("RETURN"))
    private void ip_applyFrontFace(BackendRenderPipeline newPipeline, CallbackInfo ci) {
        IPVulkanFrontFace.apply(commandBuffer);
    }
}
