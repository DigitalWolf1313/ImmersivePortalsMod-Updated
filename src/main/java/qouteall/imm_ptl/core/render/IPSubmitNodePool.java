package qouteall.imm_ptl.core.render;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import qouteall.imm_ptl.core.ducks.IESubmitNodeStorage;

import java.util.ArrayDeque;
import java.util.ArrayList;

/**
 * The submit storage is shared by the outer view and every portal view.
 * A nested render would draw and drain the nodes that the view containing it has not drawn yet.
 * So a nested render swaps in its own map of nodes, taken from this pool by nesting depth.
 */
@Environment(EnvType.CLIENT)
public class IPSubmitNodePool {
    private static final ArrayList<Int2ObjectAVLTreeMap<SubmitNodeCollection>> pool = new ArrayList<>();
    
    private static final ArrayDeque<Int2ObjectAVLTreeMap<SubmitNodeCollection>> savedSets = new ArrayDeque<>();
    
    /**
     * Installs an empty map of nodes. Every call must be paired with {@link #pop}.
     */
    public static void push(SubmitNodeStorage storage) {
        IESubmitNodeStorage ieStorage = (IESubmitNodeStorage) storage;
        int depth = savedSets.size();
        while (pool.size() <= depth) {
            pool.add(new Int2ObjectAVLTreeMap<>());
        }
        
        savedSets.push(ieStorage.ip_getSubmitsPerOrder());
        ieStorage.ip_setSubmitsPerOrder(pool.get(depth));
    }
    
    /**
     * Discards the nodes that the nested render left behind and reinstalls the saved map.
     * Vanilla drains the nodes that were drawn when it prepares the frame.
     */
    public static void pop(SubmitNodeStorage storage) {
        IESubmitNodeStorage ieStorage = (IESubmitNodeStorage) storage;
        ieStorage.ip_getSubmitsPerOrder().clear();
        ieStorage.ip_setSubmitsPerOrder(savedSets.pop());
    }
    
    public static void clearPool() {
        if (savedSets.isEmpty()) {
            pool.clear();
        }
    }
}
