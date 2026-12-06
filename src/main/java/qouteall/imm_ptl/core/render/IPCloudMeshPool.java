package qouteall.imm_ptl.core.render;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Keeps built cloud meshes on the GPU, keyed by the inputs of the mesh build.
 * Every view with the same key draws the same buffer, so each mesh is built once.
 * A pooled buffer is never rebuilt or rotated, because other views may be drawing it.
 */
public class IPCloudMeshPool {
    private static final int MAX_ENTRIES = 24;
    
    public record Key(
        CloudRenderer.RelativeCameraPos relativePos,
        CloudStatus cloudStatus,
        int cellX,
        int cellZ,
        int radiusCells
    ) {}
    
    public record Entry(MappableRingBuffer utb, int quadCount) {}
    
    private static final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    
    // The cloud texture that the entries were built from.
    public static @Nullable Object texture = null;
    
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
    
    public static void clearViewMeshes() {
        viewMeshes.clear();
    }
    
    public static @Nullable Entry get(Key key) {
        return entries.get(key);
    }
    
    public static void put(Key key, MappableRingBuffer utb, int quadCount) {
        Entry old = entries.put(key, new Entry(utb, quadCount));
        if (old != null && old.utb != utb) {
            old.utb.close();
        }
        
        Iterator<Map.Entry<Key, Entry>> it = entries.entrySet().iterator();
        while (entries.size() > MAX_ENTRIES && it.hasNext()) {
            Entry eldest = it.next().getValue();
            if (eldest.utb != utb) {
                eldest.utb.close();
                it.remove();
            }
        }
    }
    
    public static boolean owns(MappableRingBuffer utb) {
        for (Entry entry : entries.values()) {
            if (entry.utb == utb) {
                return true;
            }
        }
        return false;
    }
    
    public static void clear() {
        for (Entry entry : entries.values()) {
            entry.utb.close();
        }
        entries.clear();
        viewMeshes.clear();
        texture = null;
    }
}