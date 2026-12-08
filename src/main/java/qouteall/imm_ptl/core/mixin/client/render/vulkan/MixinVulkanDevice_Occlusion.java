package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPVulkanOcclusion;

@Mixin(VulkanDevice.class)
public class MixinVulkanDevice_Occlusion {
    /**
     * The command encoder has been destroyed by this point, so no command buffer uses the pool anymore.
     */
    @Inject(
        method = "close",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK12;vkDestroyDevice(Lorg/lwjgl/vulkan/VkDevice;Lorg/lwjgl/vulkan/VkAllocationCallbacks;)V"
        )
    )
    private void ip_destroyOcclusionPool(CallbackInfo ci) {
        IPVulkanOcclusion.destroyPool(((VulkanDevice) (Object) this).vkDevice());
    }
}
