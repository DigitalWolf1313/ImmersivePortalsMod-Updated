package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkStencilOpState;
import qouteall.imm_ptl.core.ducks.IEVulkanCommandEncoder;
import qouteall.q_misc_util.Helper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the stencil state of the Vulkan stencil portal renderer.
 * A render target with a stencil attachment is drawn with render pass layouts that have a depth-stencil format.
 * Every pipeline that is compiled for such a layout gets stencil testing baked in.
 * The reference and the compare mask are dynamic state.
 * A compare mask of zero makes the test always pass, which is how the test is turned off.
 * The stencil operation is baked into the pipeline, so only pipelines registered here ever write the stencil.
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
    
    private static final Map<RenderPassLayout, RenderPassLayout> STENCIL_LAYOUTS = new ConcurrentHashMap<>();
    
    private static volatile int formatSupport = -1;
    private static volatile boolean loggedFirstStencilPipeline = false;
    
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
     * Returns the layout with every depth attachment replaced by a depth-stencil attachment.
     * Pipelines are compiled per layout, so the result is cached to keep it the same instance.
     */
    public static RenderPassLayout withStencil(RenderPassLayout layout) {
        return STENCIL_LAYOUTS.computeIfAbsent(layout, IPVulkanStencil::buildStencilLayout);
    }
    
    private static RenderPassLayout buildStencilLayout(RenderPassLayout layout) {
        RenderPassLayout.Builder builder = RenderPassLayout.builder(layout.name() + " + Stencil");
        
        List<RenderPassLayout.Builder.Attachment> attachments = new ArrayList<>();
        for (GpuFormat format : layout.attachmentFormats()) {
            attachments.add(builder.withAttachment(
                format == GpuFormat.D32_FLOAT ? GpuFormat.D32_FLOAT_S8_UINT : format
            ));
        }
        
        for (RenderPassLayout.Subpass subpass : layout.subpasses()) {
            RenderPassLayout.Builder.Subpass newSubpass = builder.withSubpass(subpass.name());
            
            // An unused slot is stored as -1 and has to stay a gap, because the slot index is the shader binding.
            for (int i = 0; i < subpass.inputAttachments().size(); i++) {
                newSubpass.withInputAttachment(lookupAttachment(attachments, subpass.inputAttachments().getByte(i)), i);
            }
            for (int i = 0; i < subpass.colorAttachments().size(); i++) {
                newSubpass.withColorAttachment(lookupAttachment(attachments, subpass.colorAttachments().getByte(i)), i);
            }
            
            if (subpass.depthStencilAttachment() >= 0) {
                newSubpass.withDepthAttachment(attachments.get(subpass.depthStencilAttachment()));
            }
        }
        
        return builder.build();
    }
    
    @Nullable
    private static RenderPassLayout.Builder.Attachment lookupAttachment(
        List<RenderPassLayout.Builder.Attachment> attachments, int index
    ) {
        return index < 0 ? null : attachments.get(index);
    }
    
    /**
     * Returns whether the pipeline is compiled for a depth-stencil attachment and needs the stencil test added.
     * A pipeline that already has a stencil test of its own is left alone.
     */
    public static boolean addsStencilTest(CompiledRenderPipeline.CreateInfo createInfo) {
        RenderPassLayout.Subpass subpass = createInfo.subpass();
        int depthIndex = subpass.depthStencilAttachment();
        if (depthIndex < 0 || !subpass.renderPassLayout().attachmentFormats().get(depthIndex).hasStencilAspect()) {
            return false;
        }
        
        DepthStencilState depthStencilState = createInfo.depthStencilState();
        return depthStencilState == null || depthStencilState.stencilTest() == null;
    }
    
    /**
     * Bakes the stencil test into the create info of a pipeline.
     * The dynamic state array lives on the given stack, so the create info is only valid until the stack frame ends.
     */
    public static void enableStencilTest(
        VkGraphicsPipelineCreateInfo.Buffer createInfo, String pipelineName, MemoryStack stack
    ) {
        VkPipelineDepthStencilStateCreateInfo depthStencil = Objects.requireNonNull(createInfo.pDepthStencilState());
        VkPipelineDynamicStateCreateInfo dynamicState = Objects.requireNonNull(createInfo.pDynamicState());
        StencilMode mode = getMode(pipelineName);
        
        depthStencil.stencilTestEnable(true);
        applyStencilOp(depthStencil.front(), mode);
        applyStencilOp(depthStencil.back(), mode);
        
        dynamicState.pDynamicStates(stack.ints(IPVulkanFrontFace.withFrontFace(STENCIL_DYNAMIC_STATES)));
        
        if (!loggedFirstStencilPipeline) {
            loggedFirstStencilPipeline = true;
            Helper.LOGGER.info("Immersive Portals compiled its first Vulkan stencil pipeline: {}", pipelineName);
        }
    }
    
    /**
     * Clears the stencil attachment of the target to zero and keeps its color and depth.
     * A render pass cannot do this because it loads or clears the depth and the stencil together.
     * No render pass may be open.
     */
    public static void clearStencil(RenderTarget target) {
        GpuTexture depthTexture = target.getDepthTexture();
        if (depthTexture == null || !depthTexture.getFormat().hasStencilAspect()) {
            return;
        }
        
        GpuDevice device = RenderSystem.tryGetDevice();
        if (device instanceof FrontendGpuDevice frontend && frontend.backend instanceof VulkanDevice vulkanDevice) {
            ((IEVulkanCommandEncoder) (Object) vulkanDevice.createCommandEncoder()).ip_clearStencil(depthTexture);
        }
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
}
