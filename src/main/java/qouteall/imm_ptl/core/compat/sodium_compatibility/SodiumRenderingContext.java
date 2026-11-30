package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.caffeinemc.mods.sodium.client.render.chunk.async.CullTask;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.DeferredTaskList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.AsyncCameraTimingControl;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.CullType;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.EnumMap;
import java.util.Map;

/**
 * The per-view state of a Sodium render section manager.
 * While the context is switched out, it holds the state of the portal view that it belongs to.
 * While it is switched in, it holds the state of the view that it displaced.
 */
public class SodiumRenderingContext {
    public SortedRenderLists renderLists;
    
    public int renderDistance;
    
    public boolean inside = false;
    
    // The render section manager that this context is switched into.
    // Sodium replaces the manager when it reloads, which can happen while the context is switched in.
    public @Nullable Object owner = null;
    
    public long lastUsedNanos = System.nanoTime();
    
    // Null until the first terrain update of this context.
    public @Nullable Vector3d lastCameraPos = null;
    
    public double lastCameraPitch = 0;
    
    public double lastCameraYaw = 0;
    
    public @Nullable Matrix4f cullMatrix = null;
    
    // Null until the context is first switched in.
    public @Nullable FogParameters lastFogParameters = null;
    
    public boolean needsRenderListUpdate = true;
    
    public @Nullable CullTask pendingTask = null;
    
    public Map<CullType, SectionTree> cullResults = new EnumMap<>(CullType.class);
    
    public @Nullable SectionTree renderTree = null;
    
    public @Nullable DeferredTaskList taskLists = null;
    
    public boolean needsGraphUpdate = true;
    
    public boolean cameraChanged = false;
    
    public int cameraStableSince = -1;
    
    public AsyncCameraTimingControl cameraTimingControl = new AsyncCameraTimingControl();
    
    public SodiumRenderingContext(int renderDistance) {
        this.renderDistance = renderDistance;
        this.renderLists = SortedRenderLists.empty();
    }
}
