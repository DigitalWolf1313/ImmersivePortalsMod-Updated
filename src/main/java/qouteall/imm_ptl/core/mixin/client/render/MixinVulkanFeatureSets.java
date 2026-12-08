package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.IPVulkanDepthClamp;
import qouteall.imm_ptl.core.render.IPVulkanFrontFace;

import java.util.Set;

@Mixin(VulkanFeatureSets.class)
public class MixinVulkanFeatureSets {
    /**
     * The portal clipping transformation writes gl_ClipDistance in vertex shaders.
     * Vulkan rejects such shaders unless the device feature is enabled.
     * The depth clamp feature is optional, and the pipelines that need it check whether it is enabled.
     */
    @Inject(method = "optionalFeatureSets", at = @At("RETURN"), cancellable = true)
    private static void ip_addClipDistanceFeature(CallbackInfoReturnable<Set<FeatureSet>> cir) {
        Set<FeatureSet> featureSets = new ObjectOpenHashSet<>(cir.getReturnValue());
        featureSets.add(new FeatureSet(
            "Immersive Portals clip distance",
            Set.of(),
            Set.of(new VulkanFeature(VulkanFeatureSets.VK10_FEATURES_STRUCT, "shaderClipDistance"))
        ));
        featureSets.add(IPVulkanDepthClamp.FEATURE_SET);
        featureSets.add(IPVulkanFrontFace.FEATURE_SET);
        cir.setReturnValue(featureSets);
    }
}
