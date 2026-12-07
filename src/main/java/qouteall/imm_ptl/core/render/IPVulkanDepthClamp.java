package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;

import java.util.Set;

/**
 * Depth clamp keeps a portal surface that crosses the near plane from being clipped.
 * It is baked into the pipeline on Vulkan, so only the pipelines that draw portal surfaces enable it.
 */
public class IPVulkanDepthClamp {
    public static final FeatureSet FEATURE_SET = new FeatureSet(
        "Immersive Portals depth clamp",
        Set.of(),
        Set.of(new VulkanFeature(VulkanFeatureSets.VK10_FEATURES_STRUCT, "depthClamp"))
    );
    
    /**
     * The pipeline name is the string form of its location.
     */
    public static boolean shouldClamp(String pipelineName) {
        return pipelineName.startsWith("immersive_portals:pipeline/portal_area_")
            || pipelineName.startsWith("immersive_portals:pipeline/portal_draw_fb_in_area_")
            || pipelineName.equals("immersive_portals:pipeline/portal_fog")
            || pipelineName.equals("immersive_portals:pipeline/portal_shadow_area");
    }
}
