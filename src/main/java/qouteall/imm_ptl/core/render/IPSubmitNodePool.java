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
 * A nested render would draw and clear the nodes that the view containing it has not drawn yet.
 * So a nested render swaps in its own set of nodes, taken from this pool by nesting depth.
 */
@Environment(EnvType.CLIENT)
public class IPSubmitNodePool {
    private static final ArrayList<Int2ObjectAVLTreeMap<SubmitNodeCollection>> pool = new ArrayList<>();
    
    private static final ArrayDeque<Int2ObjectAVLTreeMap<SubmitNodeCollection>> savedSets = new ArrayDeque<>();
    
    /**
     * Installs an empty set of nodes. Every call must be paired with {@link #pop}.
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
     * Discards the nodes that the nested render submitted and reinstalls the saved set.
     */
    public static void pop(SubmitNodeStorage storage) {
        storage.clear();
        ((IESubmitNodeStorage) storage).ip_setSubmitsPerOrder(savedSets.pop());
    }
    
    /**
     * Recycles the pooled collections the way vanilla recycles the installed ones.
     * Called when the storage ends the frame, when no nested render is active.
     */
    public static void endFrame() {
        for (Int2ObjectAVLTreeMap<SubmitNodeCollection> set : pool) {
            set.values().removeIf(collection -> !collection.wasUsed());
            set.values().forEach(SubmitNodeCollection::endFrame);
        }
    }
    
    public static void clearPool() {
        if (savedSets.isEmpty()) {
            pool.clear();
        }
    }
}
