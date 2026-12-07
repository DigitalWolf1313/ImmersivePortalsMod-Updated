package qouteall.imm_ptl.core.render;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps built cloud meshes on the GPU, keyed by the inputs of the mesh build.
 * Every view with the same key draws the same buffer, so each mesh is built once.
 * A pooled buffer is never rebuilt or rotated, because other views may be drawing it.
 * A removed buffer is closed a few frames later, because the views of the current frame may still draw it.
 */
public class IPCloudMeshPool {
    private static final int MAX_ENTRIES = 24;
    
    private static final int RETIRE_FRAMES = 4;
    
    /**
     * Each dimension has its own renderer and its own texture instance.
     * The texture is part of the key so that renderers of different dimensions never evict each other's meshes.
     */
    public record Key(
        Object texture,
        CloudRenderer.RelativeCameraPos relativePos,
        CloudStatus cloudStatus,
        int cellX,
        int cellZ,
        int radiusCells
    ) {}
    
    public record Entry(MappableRingBuffer utb, int quadCount) {}
    
    private static final class Retired {
        final MappableRingBuffer utb;
        int framesLeft = RETIRE_FRAMES;
        
        Retired(MappableRingBuffer utb) {
            this.utb = utb;
        }
    }
    
    private static final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    
    // Every buffer that was put into the pool and is not closed yet, including the retired ones.
    private static final Set<MappableRingBuffer> liveBuffers = Collections.newSetFromMap(new IdentityHashMap<>());
    
    private static final List<Retired> retired = new ArrayList<>();
    
    /**
     * The mesh that the view at a nesting layer prepared in this frame.
     * Vanilla keeps one mesh in the shared renderer, so a nested view would otherwise replace the mesh of its outer view.
     */
    private static final Map<Integer, Entry> viewMeshes = new HashMap<>();
    
    public static void setViewMesh(int layer, @Nullable MappableRingBuffer utb, int quadCount) {
        if (utb == null) {
            viewMeshes.remove(layer);
        }
        else {
            viewMeshes.put(layer, new Entry(utb, quadCount));
        }
    }
    
    public static @Nullable Entry getViewMesh(int layer) {
        return viewMeshes.get(layer);
    }
    
    public static @Nullable Entry get(Key key) {
        return entries.get(key);
    }
    
    public static void put(Key key, MappableRingBuffer utb, int quadCount) {
        Entry old = entries.put(key, new Entry(utb, quadCount));
        liveBuffers.add(utb);
        if (old != null && old.utb != utb) {
            retire(old.utb);
        }
        
        Iterator<Map.Entry<Key, Entry>> it = entries.entrySet().iterator();
        while (entries.size() > MAX_ENTRIES && it.hasNext()) {
            Entry eldest = it.next().getValue();
            if (eldest.utb != utb) {
                retire(eldest.utb);
                it.remove();
            }
        }
    }
    
    /**
     * Returns whether the buffer is currently in the pool.
     */
    public static boolean owns(MappableRingBuffer utb) {
        for (Entry entry : entries.values()) {
            if (entry.utb == utb) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Returns whether the pool created or adopted the buffer and has not closed it yet.
     * The pool closes such a buffer itself, so other code must not close it.
     */
    public static boolean isPoolBuffer(MappableRingBuffer utb) {
        return liveBuffers.contains(utb);
    }
    
    /**
     * Removes the meshes that were built from the given texture.
     */
    public static void clearTexture(@Nullable Object texture) {
        if (texture == null) {
            return;
        }
        
        Iterator<Map.Entry<Key, Entry>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Entry> e = it.next();
            if (e.getKey().texture() == texture) {
                retire(e.getValue().utb);
                it.remove();
            }
        }
    }
    
    /**
     * Closes the buffers that were retired a few frames ago and forgets the meshes of the finished frame.
     */
    public static void onEndFrame() {
        viewMeshes.clear();
        
        Iterator<Retired> it = retired.iterator();
        while (it.hasNext()) {
            Retired r = it.next();
            if (--r.framesLeft <= 0) {
                liveBuffers.remove(r.utb);
                r.utb.close();
                it.remove();
            }
        }
    }
    
    private static void retire(MappableRingBuffer utb) {
        for (Retired r : retired) {
            if (r.utb == utb) {
                return;
            }
        }
        retired.add(new Retired(utb));
    }
}
