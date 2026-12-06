package qouteall.imm_ptl.core.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import qouteall.imm_ptl.core.ducks.IEFeatureRenderDispatcher;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;

/**
 * A feature dispatcher has one frame at a time, and its feature renderers keep their prepared data until the frame is executed.
 * A staged vertex buffer cannot take new draws after it is uploaded.
 * A nested render happens while the frame of the enclosing view is still open,
 * so it prepares and executes its frame with a dispatcher of its own.
 * Dispatchers are reused after they are released.
 */
@Environment(EnvType.CLIENT)
public class IPFeatureDispatcherPool {
    private static final ArrayDeque<FeatureRenderDispatcher> free = new ArrayDeque<>();
    
    private static final ArrayDeque<FeatureRenderDispatcher> freeImmediate = new ArrayDeque<>();
    
    // Each dispatcher for immediate draws keeps a staged vertex buffer of its own.
    private static final IdentityHashMap<FeatureRenderDispatcher, StagedVertexBuffer> immediateBuffers = new IdentityHashMap<>();
    
    /**
     * Returns a dispatcher that draws with the staged vertex buffer of the given render buffers.
     * Every call must be paired with {@link #release}.
     */
    public static FeatureRenderDispatcher acquire(FeatureRenderDispatcher base, RenderBuffers renderBuffers) {
        FeatureRenderDispatcher dispatcher = free.poll();
        if (dispatcher == null) {
            dispatcher = ((IEFeatureRenderDispatcher) base).ip_createSibling(renderBuffers);
        }
        ((IEFeatureRenderDispatcher) dispatcher).ip_setStagedVertexBuffer(renderBuffers.stagedVertexBuffer());
        return dispatcher;
    }
    
    public static void release(FeatureRenderDispatcher dispatcher) {
        free.push(dispatcher);
    }
    
    /**
     * Returns a dispatcher that draws with a staged vertex buffer that no other frame uses.
     * Every call must be paired with {@link #releaseImmediate}.
     */
    public static FeatureRenderDispatcher acquireImmediate(FeatureRenderDispatcher base, RenderBuffers renderBuffers) {
        FeatureRenderDispatcher dispatcher = freeImmediate.poll();
        if (dispatcher == null) {
            dispatcher = ((IEFeatureRenderDispatcher) base).ip_createSibling(renderBuffers);
            StagedVertexBuffer buffer = new StagedVertexBuffer(() -> "ip_immediate_features", 262144);
            immediateBuffers.put(dispatcher, buffer);
            ((IEFeatureRenderDispatcher) dispatcher).ip_setStagedVertexBuffer(buffer);
        }
        return dispatcher;
    }
    
    public static void releaseImmediate(FeatureRenderDispatcher dispatcher) {
        immediateBuffers.get(dispatcher).endDraw();
        freeImmediate.push(dispatcher);
    }
    
    /**
     * Recycles the GPU buffers of the immediate draws, as vanilla does for its own staged vertex buffer.
     */
    public static void onEndFrame() {
        for (StagedVertexBuffer buffer : immediateBuffers.values()) {
            buffer.endFrame();
        }
    }
}
