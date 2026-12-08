package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRenderingCreateInfoKHR;
import org.lwjgl.vulkan.VkStencilOpState;
import qouteall.q_misc_util.Helper;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the stencil state of the Vulkan stencil portal renderer.
 * Every pipeline that is compiled gets a second variant for render targets with a depth-stencil attachment.
 * The variant has stencil testing baked in and takes the reference and the compare mask from dynamic state.
 * A compare mask of zero makes the test always pass, which is how the test is turned off.
 * The stencil operation is baked into the variant, so only pipelines registered here ever write the stencil.
 */
public class IPVulkanStencil {
    private static final int FORMAT_D32_SFLOAT_S8_UINT = 130;
    
    // Sampled image, transfer source, transfer destination and depth-stencil attachment.
    private static final int REQUIRED_FORMAT_FEATURES = 0x1 | 0x4000 | 0x8000 | 0x200;
    
    // Viewport, scissor, stencil compare mask and stencil reference.
    private static final int[] STENCIL_DYNAMIC_STATES = {0, 1, 6, 8};
    
    /**
     * The values are the Vulkan compare and stencil operation constants.
     */
    public enum StencilMode {
        NONE(2, 0, 0, 0),
        // Passes where the stencil equals the reference and increments it where the depth test also passes.
        INCREMENT(2, 0, 3, 0),
        // Passes where the stencil is greater than the reference and replaces it with the reference.
        CLAMP(1, 0, 2, 2);
        
        public final int compareOp;
        public final int failOp;
        public final int passOp;
        public final int depthFailOp;
        
        StencilMode(int compareOp, int failOp, int passOp, int depthFailOp) {
            this.compareOp = compareOp;
            this.failOp = failOp;
            this.passOp = passOp;
            this.depthFailOp = depthFailOp;
        }
    }
    
    private static final Map<String, StencilMode> PIPELINE_MODES = new ConcurrentHashMap<>();
    
    private static final ThreadLocal<long[]> PENDING_PIPELINE = ThreadLocal.withInitial(() -> new long[1]);
    
    private static volatile int formatSupport = -1;
    private static volatile boolean loggedFirstVariant = false;
    
    /**
     * Makes the next render pass begin with a cleared stencil attachment.
     */
    public static volatile boolean clearStencilNextPass = false;
    
    private static int reference = 0;
    private static int compareMask = 0;
    
    /**
     * Declares the stencil operation of a pipeline.
     * The pipeline name is the string form of its location.
     */
    public static void register(String pipelineName, StencilMode mode) {
        if (mode != StencilMode.NONE) {
            PIPELINE_MODES.put(pipelineName, mode);
        }
    }
    
    public static StencilMode getMode(String pipelineName) {
        return PIPELINE_MODES.getOrDefault(pipelineName, StencilMode.NONE);
    }
    
    /**
     * Makes stencil-tested draws only pass where the stencil equals the value.
     */
    public static void setLimitation(int stencilValue) {
        reference = stencilValue;
        compareMask = 0xFF;
    }
    
    /**
     * Makes stencil-tested draws pass everywhere.
     */
    public static void disable() {
        reference = 0;
        compareMask = 0;
    }
    
    public static int getReference() {
        return reference;
    }
    
    public static int getCompareMask() {
        return compareMask;
    }
    
    /**
     * Returns whether the Vulkan device can render with a stencil attachment.
     */
    public static boolean isSupported() {
        if (!IPBackend.isVulkan()) {
            return false;
        }
        
        GpuDevice device = RenderSystem.tryGetDevice();
        if (device instanceof FrontendGpuDevice frontend && frontend.backend instanceof VulkanDevice vulkanDevice) {
            return supportsDepthStencilFormat(vulkanDevice.vkDevice());
        }
        return false;
    }
    
    public static boolean supportsDepthStencilFormat(VkDevice device) {
        int cached = formatSupport;
        if (cached != -1) {
            return cached == 1;
        }
        
        boolean supported;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFormatProperties properties = VkFormatProperties.calloc(stack);
            VK12.vkGetPhysicalDeviceFormatProperties(device.getPhysicalDevice(), FORMAT_D32_SFLOAT_S8_UINT, properties);
            supported = (properties.optimalTilingFeatures() & REQUIRED_FORMAT_FEATURES) == REQUIRED_FORMAT_FEATURES;
        }
        
        formatSupport = supported ? 1 : 0;
        Helper.LOGGER.info("Immersive Portals Vulkan D32_SFLOAT_S8_UINT support: {}", supported);
        return supported;
    }
    
    /**
     * Clears the stencil attachment of the target to zero and keeps its color and depth.
     */
    public static void clearStencil(RenderTarget target) {
        GpuTexture depthTexture = target.getDepthTexture();
        if (depthTexture == null || !depthTexture.getFormat().hasStencilAspect()) {
            return;
        }
        
        clearStencilNextPass = true;
        try (RenderPass ignored = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "Immersive Portals clear stencil",
            target.getColorTextureView(), Optional.empty(),
            target.getDepthTextureView(), OptionalDouble.empty()
        )) {
            // The stencil attachment is cleared when the pass begins.
        }
        finally {
            clearStencilNextPass = false;
        }
    }
    
    /**
     * Compiles the depth-stencil variant of the pipeline that is being compiled.
     * The create info is changed while the variant compiles, then it is restored.
     * The restore matters because the compile of the pipeline without depth reuses the same create info.
     * The handle is picked up by {@link #takePendingStencilPipeline()}.
     */
    public static void buildStencilVariant(
        VkDevice device, long pipelineCache, VkGraphicsPipelineCreateInfo.Buffer createInfo,
        VkAllocationCallbacks allocator, String pipelineName
    ) {
        VkPipelineRenderingCreateInfoKHR rendering = VkPipelineRenderingCreateInfoKHR.create(createInfo.pNext());
        VkPipelineDepthStencilStateCreateInfo depthStencil = Objects.requireNonNull(createInfo.pDepthStencilState());
        VkPipelineDynamicStateCreateInfo dynamicState = Objects.requireNonNull(createInfo.pDynamicState());
        
        int oldDepthFormat = rendering.depthAttachmentFormat();
        int oldStencilFormat = rendering.stencilAttachmentFormat();
        IntBuffer oldDynamicStates = dynamicState.pDynamicStates();
        StencilMode mode = getMode(pipelineName);
        
        try (MemoryStack stack = MemoryStack.stackPush()) {
            rendering.depthAttachmentFormat(FORMAT_D32_SFLOAT_S8_UINT);
            rendering.stencilAttachmentFormat(FORMAT_D32_SFLOAT_S8_UINT);
            
            depthStencil.stencilTestEnable(true);
            applyStencilOp(depthStencil.front(), mode);
            applyStencilOp(depthStencil.back(), mode);
            
            dynamicState.pDynamicStates(stack.ints(IPVulkanFrontFace.withFrontFace(STENCIL_DYNAMIC_STATES)));
            
            LongBuffer handle = stack.callocLong(1);
            int result = VK12.vkCreateGraphicsPipelines(device, pipelineCache, createInfo, allocator, handle);
            if (result == 0) {
                PENDING_PIPELINE.get()[0] = handle.get(0);
                if (!loggedFirstVariant) {
                    loggedFirstVariant = true;
                    Helper.LOGGER.info("Immersive Portals compiled its first Vulkan stencil pipeline variant: {}", pipelineName);
                }
            }
            else {
                Helper.LOGGER.error("Immersive Portals could not compile the Vulkan stencil variant of {}: {}", pipelineName, result);
            }
        }
        finally {
            rendering.depthAttachmentFormat(oldDepthFormat);
            rendering.stencilAttachmentFormat(oldStencilFormat);
            
            depthStencil.stencilTestEnable(false);
            clearStencilOp(depthStencil.front());
            clearStencilOp(depthStencil.back());
            
            dynamicState.pDynamicStates(oldDynamicStates);
        }
    }
    
    /**
     * Returns the handle of the variant that was compiled last on this thread, or zero.
     * The handle is forgotten afterwards.
     */
    public static long takePendingStencilPipeline() {
        long[] pending = PENDING_PIPELINE.get();
        long handle = pending[0];
        pending[0] = 0L;
        return handle;
    }
    
    private static void applyStencilOp(VkStencilOpState state, StencilMode mode) {
        state.failOp(mode.failOp)
            .passOp(mode.passOp)
            .depthFailOp(mode.depthFailOp)
            .compareOp(mode.compareOp)
            .compareMask(0xFF)
            .writeMask(0xFF)
            .reference(0);
    }
    
    private static void clearStencilOp(VkStencilOpState state) {
        state.failOp(0)
            .passOp(0)
            .depthFailOp(0)
            .compareOp(0)
            .compareMask(0)
            .writeMask(0)
            .reference(0);
    }
}
