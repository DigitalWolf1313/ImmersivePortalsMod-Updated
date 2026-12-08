package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkQueryPoolCreateInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.Helper;

import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Occlusion culling of portals on the Vulkan backend.
 * A query wraps the draw of the portal view area.
 * The result is read in a later frame, because the commands only run when the frame is submitted.
 * The latest known result decides whether the portal is rendered.
 * A portal that was seen as occluded is drawn as a probe that has no side effects.
 * This way a stale result never leaves a black area or a hole in the stencil.
 */
public class IPVulkanOcclusion {
    private static final int OCCLUSION_QUERY_TYPE = 0;
    private static final int POOL_SIZE = 512;
    private static final int MAX_PENDING_SCOPES = 4;
    private static final int STALE_FRAME_COUNT = 120;
    
    // Reads 64-bit values together with their availability, without waiting.
    private static final int RESULT_FLAGS = 0x1 | 0x4;
    
    private static final int NOT_READY = -1;
    private static final int OCCLUDED = 0;
    private static final int VISIBLE = 1;
    
    private record Key(UUID portalId, List<UUID> renderingDescription) {
    }
    
    /**
     * The queries of one portal test.
     * It owns one slot for every render pass that was created during the test, because a slot cannot begin twice without a reset.
     */
    private static class Scope {
        final IntArrayList slots = new IntArrayList();
    }
    
    private static class State {
        final ArrayDeque<Scope> pending = new ArrayDeque<>();
        boolean lastVisible = true;
        int lastTestFrame;
        int lastIssueFrame = Integer.MIN_VALUE;
        
        State(int frame) {
            this.lastTestFrame = frame;
        }
    }
    
    private static final Map<Key, State> STATES = new HashMap<>();
    private static final IntArrayList FREE_SLOTS = new IntArrayList();
    
    private static long poolHandle = 0L;
    private static long poolDeviceAddress = 0L;
    private static boolean disabled = false;
    private static int sweptFrame = Integer.MIN_VALUE;
    
    @Nullable
    private static Scope activeScope = null;
    private static int activeSlot = -1;
    private static boolean probing = false;
    
    /**
     * Runs the draw of the portal view area and returns whether the portal should be rendered.
     * The draw must run every frame, because it may also write the stencil and the depth.
     * A portal without a result yet counts as visible.
     */
    public static boolean renderAndDecideVisibility(Portal portal, Runnable queryRendering) {
        VulkanDevice device = ensurePool();
        if (device == null) {
            queryRendering.run();
            return true;
        }
        
        VkDevice vkDevice = device.vkDevice();
        int frame = RenderStates.frameIndex;
        sweepStates(vkDevice, frame);
        
        // The rendering description may contain null entries, so an immutable copy cannot be used here.
        Key key = new Key(portal.getUUID(), new ArrayList<>(WorldRenderInfo.getRenderingDescription()));
        State state = STATES.computeIfAbsent(key, k -> new State(frame));
        
        resolve(vkDevice, state);
        
        // A portal that was not tested in the previous frame has no trustworthy result.
        if (state.lastTestFrame != frame && state.lastTestFrame != frame - 1) {
            state.lastVisible = true;
        }
        state.lastTestFrame = frame;
        
        boolean visible = state.lastVisible;
        
        Scope scope = null;
        if (state.lastIssueFrame != frame && state.pending.size() < MAX_PENDING_SCOPES) {
            scope = new Scope();
        }
        
        activeScope = scope;
        probing = !visible;
        try {
            queryRendering.run();
        }
        finally {
            activeScope = null;
            probing = false;
        }
        
        if (scope != null && !scope.slots.isEmpty()) {
            state.pending.addLast(scope);
            state.lastIssueFrame = frame;
        }
        
        return visible;
    }
    
    /**
     * Returns whether the current portal area draw is a probe.
     * A probe must not change the color, the depth or the stencil.
     */
    public static boolean isProbing() {
        return probing;
    }
    
    /**
     * Called by the command encoder mixin after a render pass has begun.
     * The query begins inside the render pass, because a query that begins inside a render pass must also end inside it.
     */
    public static void onRenderPassBegun(@Nullable VkCommandBuffer commandBuffer) {
        Scope scope = activeScope;
        if (scope == null || commandBuffer == null || disabled) {
            return;
        }
        
        int slot = allocateSlot();
        if (slot < 0) {
            return;
        }
        
        VK12.vkCmdBeginQuery(commandBuffer, poolHandle, slot, 0);
        scope.slots.add(slot);
        activeSlot = slot;
    }
    
    /**
     * Called by the command encoder mixin before a render pass ends.
     */
    public static void onRenderPassEnding(@Nullable VkCommandBuffer commandBuffer) {
        int slot = activeSlot;
        if (slot < 0 || commandBuffer == null) {
            return;
        }
        
        activeSlot = -1;
        VK12.vkCmdEndQuery(commandBuffer, poolHandle, slot);
    }
    
    /**
     * Called by the device mixin before the device is destroyed.
     */
    public static void destroyPool(VkDevice vkDevice) {
        if (poolHandle != 0L && poolDeviceAddress == vkDevice.address()) {
            VK12.vkDestroyQueryPool(vkDevice, poolHandle, null);
            poolHandle = 0L;
            poolDeviceAddress = 0L;
            STATES.clear();
            FREE_SLOTS.clear();
        }
    }
    
    @Nullable
    private static VulkanDevice getVulkanDevice() {
        GpuDevice gpuDevice = RenderSystem.tryGetDevice();
        if (gpuDevice instanceof FrontendGpuDevice frontend && frontend.backend instanceof VulkanDevice vulkanDevice) {
            return vulkanDevice;
        }
        return null;
    }
    
    /**
     * Returns the Vulkan device, or null when the occlusion queries cannot be used.
     */
    @Nullable
    private static VulkanDevice ensurePool() {
        if (disabled) {
            return null;
        }
        
        VulkanDevice device = getVulkanDevice();
        if (device == null) {
            return null;
        }
        
        VkDevice vkDevice = device.vkDevice();
        if (poolHandle != 0L && poolDeviceAddress == vkDevice.address()) {
            return device;
        }
        
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkQueryPoolCreateInfo createInfo = VkQueryPoolCreateInfo.calloc(stack).sType$Default();
            createInfo.queryType(OCCLUSION_QUERY_TYPE);
            createInfo.queryCount(POOL_SIZE);
            LongBuffer handle = stack.callocLong(1);
            int result = VK12.vkCreateQueryPool(vkDevice, createInfo, null, handle);
            if (result != 0) {
                disable("the query pool could not be created, result " + result);
                return null;
            }
            poolHandle = handle.get(0);
        }
        
        // A new pool has undefined query states, so every slot is reset before its first use.
        VK12.vkResetQueryPool(vkDevice, poolHandle, 0, POOL_SIZE);
        poolDeviceAddress = vkDevice.address();
        
        STATES.clear();
        FREE_SLOTS.clear();
        for (int i = POOL_SIZE - 1; i >= 0; i--) {
            FREE_SLOTS.add(i);
        }
        
        Helper.LOGGER.info("Immersive Portals created a Vulkan occlusion query pool of {} slots", POOL_SIZE);
        return device;
    }
    
    private static void disable(String reason) {
        disabled = true;
        Helper.LOGGER.error("Immersive Portals disabled the Vulkan occlusion culling: {}", reason);
    }
    
    private static int allocateSlot() {
        if (FREE_SLOTS.isEmpty()) {
            return -1;
        }
        return FREE_SLOTS.removeInt(FREE_SLOTS.size() - 1);
    }
    
    /**
     * A slot is only reset once its result is available, because resetting a slot that is still in use is invalid.
     */
    private static void releaseSlots(VkDevice vkDevice, Scope scope) {
        if (disabled) {
            return;
        }
        
        for (int i = 0; i < scope.slots.size(); i++) {
            int slot = scope.slots.getInt(i);
            VK12.vkResetQueryPool(vkDevice, poolHandle, slot, 1);
            FREE_SLOTS.add(slot);
        }
    }
    
    /**
     * Consumes the results that are available, oldest first.
     * The newest available result becomes the last known visibility.
     */
    private static void resolve(VkDevice vkDevice, State state) {
        while (!state.pending.isEmpty()) {
            Scope scope = state.pending.peekFirst();
            int result = readScope(vkDevice, scope);
            if (result == NOT_READY) {
                return;
            }
            
            state.pending.removeFirst();
            releaseSlots(vkDevice, scope);
            
            boolean visible = result == VISIBLE;
            state.lastVisible = visible;
        }
    }
    
    /**
     * Returns NOT_READY until the results of all slots of the scope are available.
     */
    private static int readScope(VkDevice vkDevice, Scope scope) {
        boolean anySamples = false;
        
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer data = stack.callocLong(2);
            for (int i = 0; i < scope.slots.size(); i++) {
                data.put(0, 0L);
                data.put(1, 0L);
                int result = VK12.vkGetQueryPoolResults(
                    vkDevice, poolHandle, scope.slots.getInt(i), 1, data, 16L, RESULT_FLAGS
                );
                if (result < 0) {
                    disable("a query result could not be read, result " + result);
                    return VISIBLE;
                }
                if (data.get(1) == 0L) {
                    return NOT_READY;
                }
                anySamples |= data.get(0) != 0L;
            }
        }
        
        return anySamples ? VISIBLE : OCCLUDED;
    }
    
    /**
     * Drops the state of portals that were not tested for a while.
     * It runs once per frame and also consumes the results of portals that are not tested anymore.
     */
    private static void sweepStates(VkDevice vkDevice, int frame) {
        if (sweptFrame == frame) {
            return;
        }
        sweptFrame = frame;
        
        Iterator<State> iterator = STATES.values().iterator();
        while (iterator.hasNext()) {
            State state = iterator.next();
            resolve(vkDevice, state);
            if (state.pending.isEmpty() && frame - state.lastTestFrame > STALE_FRAME_COUNT) {
                iterator.remove();
            }
        }
    }
}
