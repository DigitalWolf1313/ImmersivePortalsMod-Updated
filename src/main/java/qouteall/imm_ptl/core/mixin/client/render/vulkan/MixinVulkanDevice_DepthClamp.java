package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.ducks.IEVulkanDevice;
import qouteall.imm_ptl.core.render.IPVulkanDepthClamp;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;

@Mixin(VulkanDevice.class)
public class MixinVulkanDevice_DepthClamp implements IEVulkanDevice {
    @Shadow
    @Final
    private FeatureSet enabledFeatures;
    
    @Override
    public boolean ip_isDepthClampEnabled() {
        return enabledFeatures.contains(IPVulkanDepthClamp.FEATURE_SET);
    }
    
    @Override
    public boolean ip_isDynamicFrontFaceEnabled() {
        return enabledFeatures.contains(IPVulkanFrontFace.FEATURE_SET);
    }
}
