package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.EXTExtendedDynamicState;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDeviceExtendedDynamicStateFeaturesEXT;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import qouteall.q_misc_util.Helper;

import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Set;

/**
 * Flips the front face of every pipeline while rendering inside an odd number of mirrors.
 * A mirror reverses the winding of the triangles, so back face culling would keep the wrong faces.
 * OpenGL changes the culled face for this, but Vulkan bakes the culling into the pipeline.
 * The front face is therefore dynamic state, which needs the extended dynamic state extension.
 */
public class IPVulkanFrontFace {
    public static final VulkanPNextStruct FEATURES_STRUCT =
        new VulkanPNextStruct(VkPhysicalDeviceExtendedDynamicStateFeaturesEXT.class);
    
    public static final FeatureSet FEATURE_SET = new FeatureSet(
        "Immersive Portals dynamic front face",
        Set.of("VK_EXT_extended_dynamic_state"),
        Set.of(new VulkanFeature(FEATURES_STRUCT, "extendedDynamicState"))
    );
    
    private static final int DYNAMIC_STATE_FRONT_FACE = 1000267001;
    private static final int FRONT_FACE_COUNTER_CLOCKWISE = 0;
    private static final int FRONT_FACE_CLOCKWISE = 1;
    
    // Scissor and viewport, which are the dynamic states of every pipeline.
    private static final int[] BASE_DYNAMIC_STATES = {1, 0};
    
    @Nullable
    private static IntBuffer pipelineDynamicStates = null;
    
    private static volatile boolean dynamicEnabled = false;
    private static boolean mirrored = false;
    private static boolean warnedUnsupported = false;
    
    /**
     * Called when a pipeline is compiled.
     * The dynamic state buffer is never freed, because the create info is reused for several compiles.
     * Create infos without a dynamic state, such as pipeline library parts, are left unchanged.
     */
    public static void onPipelineCompile(boolean deviceSupportsIt, VkGraphicsPipelineCreateInfo.Buffer createInfo) {
        if (!deviceSupportsIt) {
            return;
        }
        
        if (!dynamicEnabled) {
            dynamicEnabled = true;
            Helper.LOGGER.info("Immersive Portals renders mirrors with a dynamic Vulkan front face");
        }
        
        VkPipelineDynamicStateCreateInfo dynamicState = createInfo.pDynamicState();
        if (dynamicState != null) {
            dynamicState.pDynamicStates(getPipelineDynamicStates());
        }
    }
    
    /**
     * Returns whether pipelines compiled from now on have a dynamic front face.
     * It becomes true when the first Minecraft pipeline is compiled on a device that supports it.
     */
    public static boolean isDynamicEnabled() {
        return dynamicEnabled;
    }
    
    private static synchronized IntBuffer getPipelineDynamicStates() {
        if (pipelineDynamicStates == null) {
            IntBuffer buffer = MemoryUtil.memAllocInt(BASE_DYNAMIC_STATES.length + 1);
            for (int i = 0; i < BASE_DYNAMIC_STATES.length; i++) {
                buffer.put(i, BASE_DYNAMIC_STATES[i]);
            }
            buffer.put(BASE_DYNAMIC_STATES.length, DYNAMIC_STATE_FRONT_FACE);
            pipelineDynamicStates = buffer;
        }
        return pipelineDynamicStates;
    }
    
    /**
     * Adds the front face to a list of dynamic states when pipelines use it.
     */
    public static int[] withFrontFace(int[] states) {
        if (!dynamicEnabled) {
            return states;
        }
        
        int[] result = Arrays.copyOf(states, states.length + 1);
        result[states.length] = DYNAMIC_STATE_FRONT_FACE;
        return result;
    }
    
    public static void setMirrored(boolean value) {
        mirrored = value;
        
        if (value && !dynamicEnabled && !warnedUnsupported) {
            warnedUnsupported = true;
            Helper.LOGGER.warn("The Vulkan device has no extended dynamic state, so mirrors cull the wrong faces");
        }
    }
    
    /**
     * Called after a pipeline is bound.
     * The front face is undefined after a bind until it is set again.
     */
    public static void apply(VkCommandBuffer commandBuffer) {
        if (dynamicEnabled) {
            EXTExtendedDynamicState.vkCmdSetFrontFaceEXT(
                commandBuffer, mirrored ? FRONT_FACE_COUNTER_CLOCKWISE : FRONT_FACE_CLOCKWISE
            );
        }
    }
}
