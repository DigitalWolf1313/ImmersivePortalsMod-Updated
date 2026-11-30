package qouteall.imm_ptl.core.render;

import net.minecraft.client.renderer.LevelRenderer;

import java.util.IdentityHashMap;

/**
 * Tracks how many views are currently rendering with each level renderer.
 * A portal view of the same dimension shares its level renderer with the outer view.
 */
public class SectionUploadGuard {
    private static final IdentityHashMap<LevelRenderer, Integer> viewDepths = new IdentityHashMap<>();
    
    /**
     * Returns whether the outer renderer was newly registered and must be passed to {@link #exit}.
     */
    public static boolean enter(LevelRenderer outer, LevelRenderer inner) {
        boolean markedOuter = !viewDepths.containsKey(outer);
        if (markedOuter) {
            viewDepths.put(outer, 1);
        }
        viewDepths.merge(inner, 1, Integer::sum);
        return markedOuter;
    }
    
    public static void exit(LevelRenderer outer, LevelRenderer inner, boolean markedOuter) {
        viewDepths.computeIfPresent(inner, (k, v) -> v <= 1 ? null : v - 1);
        if (markedOuter) {
            viewDepths.remove(outer);
        }
    }
    
    /**
     * Returns true when the renderer is already used by an outer view that has not finished drawing.
     * Uploading staged section buffers then would free regions that the outer draw lists still reference.
     */
    public static boolean isUploadBlocked(LevelRenderer renderer) {
        return viewDepths.getOrDefault(renderer, 0) >= 2;
    }
}
