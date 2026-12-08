package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.IPVulkanOcclusion;

@Mixin(VulkanCommandEncoder.class)
public class MixinVulkanCommandEncoder_Occlusion {
    private static final String CREATE_RENDER_PASS =
        "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)" +
            "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;";
    
    @Shadow
    private VkCommandBuffer currentCommandBuffer;
    
    /**
     * The command buffer already exists at this point, because beginning the render pass recorded into it.
     */
    @Inject(method = CREATE_RENDER_PASS, at = @At("RETURN"))
    private void ip_beginOcclusionQuery(
        RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPassBackend> cir
    ) {
        IPVulkanOcclusion.onRenderPassBegun(currentCommandBuffer);
    }
    
    @Inject(method = "submitRenderPass", at = @At("HEAD"))
    private void ip_endOcclusionQuery(CallbackInfo ci) {
        IPVulkanOcclusion.onRenderPassEnding(currentCommandBuffer);
    }
}
