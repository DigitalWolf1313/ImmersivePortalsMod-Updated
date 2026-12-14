package qouteall.imm_ptl.core.compat.mixin.voxy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives each portal view its own list of visible sections for Voxy's chunk bound pass.
 * Sodium collects the visible sections again for every view in a frame,
 * but Voxy keeps a single list per render system.
 * With a shared list, a view rasterizes the bounds of another view,
 * so the LoD is not hidden behind the nearby vanilla chunks and flickers over them.
 * The active view's data lives in the store's own fields, and the other views are parked in a map.
 * The view is only switched in reset and preRender,
 * since every batch of put calls directly follows a reset of the same view.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.client.core.rendering.bounding.StreamedBoundStore", remap = false)
public class MixinVoxyStreamedBoundStore {
    @Shadow
    private int count;
    
    @Shadow
    private boolean didChange;
    
    @Shadow
    private int[] visibleSections;
    
    // This matches the initial array size of Voxy's store.
    @Unique
    private static final int iPortals$INITIAL_ARRAY_SIZE = (1 << 12) * 2;
    
    @Unique
    private static final int iPortals$MAX_PARKED_VIEWS = 32;
    
    // The map is access ordered and holds only the views that are not active.
    // Mixin's field initializer merging is unreliable for @Pseudo mixins,
    // so iPortals$activate creates it on first use.
    @Unique
    private Map<List<Portal>, iPortals$Slot> iPortals$parkedViews;
    
    @Unique
    private List<Portal> iPortals$activePath;
    
    @Inject(method = "reset", at = @At("HEAD"))
    private void iPortals$onReset(CallbackInfo ci) {
        this.iPortals$activate();
    }
    
    // The upload flag is raised on a switch, so the buffer always holds the active view's sections.
    @Inject(method = "preRender", at = @At("HEAD"))
    private void iPortals$onPreRender(@Coerce Object viewport, CallbackInfo ci) {
        this.iPortals$activate();
    }
    
    @Inject(method = "free", at = @At("HEAD"))
    private void iPortals$onFree(CallbackInfo ci) {
        if (this.iPortals$parkedViews != null) {
            this.iPortals$parkedViews.clear();
        }
    }
    
    @Unique
    private void iPortals$activate() {
        List<Portal> path = PortalRendering.getPortalPath();
        
        if (this.iPortals$parkedViews == null) {
            // The first view to touch the store owns the initial fields.
            this.iPortals$parkedViews = new LinkedHashMap<>(8, 0.75f, true);
            this.iPortals$activePath = List.copyOf(path);
            return;
        }
        
        if (path.equals(this.iPortals$activePath)) {
            return;
        }
        
        this.iPortals$parkedViews.put(
            this.iPortals$activePath, new iPortals$Slot(this.visibleSections, this.count)
        );
        
        iPortals$Slot incoming = this.iPortals$parkedViews.remove(path);
        if (incoming == null) {
            this.visibleSections = new int[iPortals$INITIAL_ARRAY_SIZE];
            this.count = 0;
        }
        else {
            this.visibleSections = incoming.sections;
            this.count = incoming.count;
        }
        
        this.iPortals$activePath = List.copyOf(path);
        this.didChange = true;
        
        while (this.iPortals$parkedViews.size() > iPortals$MAX_PARKED_VIEWS) {
            var iterator = this.iPortals$parkedViews.entrySet().iterator();
            iterator.next();
            iterator.remove();
        }
    }
    
    @Unique
    private static final class iPortals$Slot {
        private final int[] sections;
        private final int count;
        
        private iPortals$Slot(int[] sections, int count) {
            this.sections = sections;
            this.count = count;
        }
    }
}
