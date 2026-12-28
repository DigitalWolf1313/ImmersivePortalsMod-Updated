package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.CameraMovement;
import net.caffeinemc.mods.sodium.client.render.chunk.async.CullTask;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.DeferredTaskList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.AsyncCameraTimingControl;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.CullType;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.sodium_compatibility.IESodiumQueuedSectionStorage;
import qouteall.imm_ptl.core.compat.sodium_compatibility.IESodiumRenderSectionManager;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumRenderingContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// The outer view and each portal view have their own section search state.
// The state is swapped with the active one when the view is switched,
// otherwise the views would consume each other's search results and cull timing.
@Mixin(value = RenderSectionManager.class, remap = false)
public class MixinSodiumRenderSectionManager implements IESodiumRenderSectionManager {
    // A portal view that was not rendered for this long loses its state.
    @Unique
    private static final long IP_STALE_CONTEXT_NANOS = 5_000_000_000L;
    
    // The read phase may stay open this long before new cull tasks are held back.
    @Unique
    private static final long IP_READ_PHASE_MAX_NANOS = 100_000_000L;
    
    @Unique
    private long ip_lastNoTaskNanos = System.nanoTime();
    
    // While set, no new cull task is started, so the running ones can finish and the read phase can end.
    @Unique
    private boolean ip_drainingTasks = false;
    
    @Shadow
    @Final
    private ClientLevel level;
    
    @Shadow
    @Final
    @Mutable
    private int renderDistance;
    
    @Shadow
    @Final
    private SectionStorage renderSections;
    
    @Shadow
    private @NotNull SortedRenderLists renderLists;
    
    @Shadow
    private boolean needsRenderListUpdate;
    
    @Shadow
    private int frame;
    
    @Shadow
    private SectionTree renderTree;
    
    @Shadow
    private CullTask pendingTask;
    
    @Shadow
    @Final
    @Mutable
    private Map<CullType, SectionTree> cullResults;
    
    @Shadow
    private DeferredTaskList taskLists;
    
    @Shadow
    private boolean needsGraphUpdate;
    
    @Shadow
    private boolean cameraChanged;
    
    @Shadow
    private int cameraStableSince;
    
    @Shadow
    @Final
    @Mutable
    private AsyncCameraTimingControl cameraTimingControl;
    
    @Shadow
    private float getSearchDistanceForCullType(CullType cullType, FogParameters fogParameters) {
        throw new RuntimeException();
    }
    
    @Unique
    private final Map<List<UUID>, SodiumRenderingContext> ip_contexts = new HashMap<>();
    
    // The tasks of removed views that may still be running.
    // They read the section storage until they are done.
    @Unique
    private final List<CullTask> ip_orphanedTasks = new ArrayList<>();
    
    @Override
    public SodiumRenderingContext ip_acquireContext(List<UUID> portalPath, int renderDistance) {
        long now = System.nanoTime();
        ip_removeStaleContexts(now);
        
        SodiumRenderingContext context = ip_contexts.get(portalPath);
        if (context == null) {
            context = new SodiumRenderingContext(renderDistance);
            ip_contexts.put(portalPath, context);
        }
        
        context.renderDistance = renderDistance;
        context.lastUsedNanos = now;
        return context;
    }
    
    @Unique
    private void ip_removeStaleContexts(long now) {
        Iterator<SodiumRenderingContext> iterator = ip_contexts.values().iterator();
        while (iterator.hasNext()) {
            SodiumRenderingContext context = iterator.next();
            if (context.inside || now - context.lastUsedNanos < IP_STALE_CONTEXT_NANOS) {
                continue;
            }
            
            iterator.remove();
            
            CullTask task = context.pendingTask;
            context.pendingTask = null;
            if (ip_isTaskRunning(task) && !task.cancelIfNotStarted()) {
                ip_orphanedTasks.add(task);
            }
        }
    }
    
    @Unique
    private static boolean ip_isTaskRunning(@Nullable CullTask task) {
        return task != null && !task.isDone() && !task.isCancelled();
    }
    
    // A task only reads the section storage while it runs, but Sodium keeps the read phase until its view consumes the result.
    // A view that is not rendered never consumes it, so the storage would queue section changes indefinitely.
    // The read phase is therefore ended whenever no task of any view of this manager is running.
    @Inject(method = "prepareRenderTrees", at = @At("HEAD"))
    private void ip_endReadPhaseIfNoTaskRunning(
        Camera camera, Viewport viewport, FogParameters fogParameters, boolean spectator, CallbackInfo ci
    ) {
        ip_orphanedTasks.removeIf(task -> !ip_isTaskRunning(task));
        
        int running = ip_orphanedTasks.size();
        if (ip_isTaskRunning(pendingTask)) {
            running++;
        }
        for (SodiumRenderingContext context : ip_contexts.values()) {
            if (ip_isTaskRunning(context.pendingTask)) {
                running++;
            }
        }
        
        long now = System.nanoTime();
        
        if (running == 0) {
            ((IESodiumQueuedSectionStorage) renderSections).ip_endSafeReadPhase();
            ip_lastNoTaskNanos = now;
            ip_drainingTasks = false;
        }
        else if (!ip_drainingTasks && now - ip_lastNoTaskNanos > IP_READ_PHASE_MAX_NANOS) {
            ip_drainingTasks = true;
        }
    }
    
    // The views of a manager start tasks so often that some task is almost always running.
    // The queued section changes would then never be applied, and new chunks would not be rendered.
    // Holding back new tasks lets the running ones finish, which ends the read phase.
    @Inject(method = "scheduleAsyncWork", at = @At("HEAD"), cancellable = true)
    private void ip_holdBackTaskWhileDraining(
        Camera camera, Viewport viewport, FogParameters fogParameters, boolean spectator, CallbackInfo ci
    ) {
        if (ip_drainingTasks) {
            ci.cancel();
        }
    }
    
    // The local tree is frustum tested and ray occluded from the camera position.
    // In a portal view the camera is behind the destination plane,
    // so its rays are blocked by the terrain around the camera and nearly everything is culled.
    // Portal views use the wider trees, which are searched from the portal opening.
    @Inject(method = "findBestTree", at = @At("HEAD"), cancellable = true)
    private void ip_skipLocalTreeInPortalView(
        Viewport viewport, FogParameters fogParameters, CallbackInfoReturnable<SectionTree> cir
    ) {
        if (!PortalRendering.isRendering()) {
            return;
        }
        
        for (CullType type : CullType.NARROW_TO_WIDE) {
            if (type == CullType.LOCAL) {
                continue;
            }
            
            SectionTree tree = cullResults.get(type);
            if (tree == null) {
                continue;
            }
            
            if (tree.isValidFor(viewport, getSearchDistanceForCullType(type, fogParameters))) {
                cir.setReturnValue(tree);
                return;
            }
        }
        
        cir.setReturnValue(null);
    }
    
    // The sorted translucent indices of a section are shared by every view of this manager.
    // In the player's dimension they must follow the main camera, also while a portal view or mirror
    // of that dimension submits the sort and mesh tasks or integrates their results.
    @Unique
    private boolean ip_isSortingOwnedByMainView() {
        return WorldRenderInfo.isRendering() && level.dimension() == RenderStates.originalPlayerDimension;
    }
    
    @ModifyExpressionValue(
        method = {"createSortTask", "createRebuildTask", "processChunkBuildResults"},
        at = @At(
            value = "FIELD",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;cameraPosition:Lorg/joml/Vector3dc;"
        )
    )
    private Vector3dc ip_useMainCameraForSorting(Vector3dc original) {
        if (!ip_isSortingOwnedByMainView()) {
            return original;
        }
        
        Vec3 pos = RenderStates.originalCamera.position();
        return new Vector3d(pos.x, pos.y, pos.z);
    }
    
    // The movement of a portal camera would re-sort the sections around it, not around the main camera.
    @Inject(method = "processGFNIMovement", at = @At("HEAD"), cancellable = true)
    private void ip_ignorePortalCameraMovement(CameraMovement movement, CallbackInfo ci) {
        if (ip_isSortingOwnedByMainView()) {
            ci.cancel();
        }
    }
    
    // A graph change affects every view, including the ones that are switched out.
    @Inject(method = "markGraphDirty", at = @At("HEAD"))
    private void ip_markAllViewsDirty(CallbackInfo ci) {
        for (SodiumRenderingContext context : ip_contexts.values()) {
            context.needsGraphUpdate = true;
            context.needsRenderListUpdate = true;
        }
    }
    
    @Override
    public void ip_swapContext(SodiumRenderingContext context) {
        Validate.isTrue(context.renderDistance != 0, "Render distance cannot be 0");
        Validate.isTrue(context.renderLists != null);
        
        SortedRenderLists renderListsTmp = renderLists;
        renderLists = context.renderLists;
        context.renderLists = renderListsTmp;
        
        int renderDistanceTmp = renderDistance;
        renderDistance = context.renderDistance;
        context.renderDistance = renderDistanceTmp;
        
        boolean needsRenderListUpdateTmp = needsRenderListUpdate;
        needsRenderListUpdate = context.needsRenderListUpdate;
        context.needsRenderListUpdate = needsRenderListUpdateTmp;
        
        CullTask pendingTaskTmp = pendingTask;
        pendingTask = context.pendingTask;
        context.pendingTask = pendingTaskTmp;
        
        Map<CullType, SectionTree> cullResultsTmp = cullResults;
        cullResults = context.cullResults;
        context.cullResults = cullResultsTmp;
        
        SectionTree renderTreeTmp = renderTree;
        renderTree = context.renderTree;
        context.renderTree = renderTreeTmp;
        
        DeferredTaskList taskListsTmp = taskLists;
        taskLists = context.taskLists;
        context.taskLists = taskListsTmp;
        
        boolean needsGraphUpdateTmp = needsGraphUpdate;
        needsGraphUpdate = context.needsGraphUpdate;
        context.needsGraphUpdate = needsGraphUpdateTmp;
        
        boolean cameraChangedTmp = cameraChanged;
        cameraChanged = context.cameraChanged;
        context.cameraChanged = cameraChangedTmp;
        
        int cameraStableSinceTmp = cameraStableSince;
        cameraStableSince = context.cameraStableSince;
        context.cameraStableSince = cameraStableSinceTmp;
        
        AsyncCameraTimingControl cameraTimingControlTmp = cameraTimingControl;
        cameraTimingControl = context.cameraTimingControl;
        context.cameraTimingControl = cameraTimingControlTmp;
        
        boolean entering = !context.inside;
        context.inside = entering;
        
        // The render lists of a view are rebuilt from its trees whenever it is entered.
        // Each portal layer has its own per-region render lists and batch caches,
        // so the lists of the view that is switched back in stay valid.
        if (entering) {
            needsRenderListUpdate = true;
        }
    }
    
    // The search results of the main view describe the sections around the position the player had when it was last the main view.
    // The portal view of the same dimension has searched around the position the player teleports to,
    // so it already knows the sections that were loaded while the portal view was visible.
    // The displaced results go to the portal view context, which is marked dirty so that it searches again.
    @Override
    public void ip_adoptPortalViewResults(List<UUID> portalPath) {
        SodiumRenderingContext context = ip_contexts.get(portalPath);
        if (context == null || context.inside) {
            return;
        }
        
        Map<CullType, SectionTree> cullResultsTmp = cullResults;
        cullResults = context.cullResults;
        context.cullResults = cullResultsTmp;
        
        // The local tree is only valid for the camera that searched it.
        cullResults.remove(CullType.LOCAL);
        
        SectionTree renderTreeTmp = renderTree;
        renderTree = context.renderTree;
        context.renderTree = renderTreeTmp;
        
        DeferredTaskList taskListsTmp = taskLists;
        taskLists = context.taskLists;
        context.taskLists = taskListsTmp;
        
        // The pending task of the portal view is the one that produces the newest results.
        // The displaced task is abandoned, but it may still be reading the section storage.
        CullTask displacedTask = pendingTask;
        pendingTask = context.pendingTask;
        context.pendingTask = null;
        if (ip_isTaskRunning(displacedTask) && !displacedTask.cancelIfNotStarted()) {
            ip_orphanedTasks.add(displacedTask);
        }
        
        needsGraphUpdate = true;
        needsRenderListUpdate = true;
        context.needsGraphUpdate = true;
        context.needsRenderListUpdate = true;
        
    }
    
    // After the player leaves the dimension, it is drawn through the reverse portal from about the same position.
    // The results of the main view are still valid for that portal view,
    // so it does not have to wait for its own search before it can show anything.
    @Override
    public void ip_stashMainViewAsPortalView(List<UUID> portalPath) {
        SodiumRenderingContext context = ip_acquireContext(portalPath, renderDistance);
        if (context.inside) {
            return;
        }
        
        Map<CullType, SectionTree> cullResultsTmp = cullResults;
        cullResults = context.cullResults;
        context.cullResults = cullResultsTmp;
        
        // The local tree is only valid for the camera that searched it.
        context.cullResults.remove(CullType.LOCAL);
        
        SectionTree renderTreeTmp = renderTree;
        renderTree = context.renderTree;
        context.renderTree = renderTreeTmp;
        
        DeferredTaskList taskListsTmp = taskLists;
        taskLists = context.taskLists;
        context.taskLists = taskListsTmp;
        
        // The pending task keeps running and is consumed by the portal view when it is done.
        CullTask pendingTaskTmp = pendingTask;
        pendingTask = context.pendingTask;
        context.pendingTask = pendingTaskTmp;
        
        // The portal view still searches again from its own camera.
        context.needsGraphUpdate = true;
        context.needsRenderListUpdate = true;
        
    }
    
    /**
     * The section visibility information is wrong after a portal view has searched the sections.
     * Vanilla collects visible entities before the main view updates the terrain,
     * so that can also happen before any portal is rendered in the current frame.
     * Just cancel this optimization in those cases.
     * isBoxVisible() is currently only used for culling entities.
     */
    @Inject(method = "isBoxVisible", at = @At("HEAD"), cancellable = true)
    private void onIsBoxVisible(
        double x1, double y1, double z1, double x2, double y2, double z2,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (RenderStates.portalsRenderedThisFrame != 0 || SodiumInterface.lastSectionSearchWasForPortal) {
            cir.setReturnValue(true);
        }
    }
    
}
