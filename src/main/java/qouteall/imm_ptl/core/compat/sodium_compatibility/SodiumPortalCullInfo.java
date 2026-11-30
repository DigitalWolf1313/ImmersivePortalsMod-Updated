package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalOpeningSections;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

/**
 * The portal state that a Sodium cull task needs.
 * Sodium runs the section search on its async cull thread, where the portal rendering state is not valid.
 * The info is captured on the main thread when the task is created.
 */
public class SodiumPortalCullInfo {
    /**
     * Holds the info of the task that is running on the current thread.
     * It is null while a task for the outer view runs.
     */
    public static final ThreadLocal<SodiumPortalCullInfo> ACTIVE = new ThreadLocal<>();
    
    public final boolean useOcclusionCulling;
    
    public final @Nullable SectionPos modifiedStartPoint;
    
    // The packed sections that the flat portal opening passes through.
    // It is the search start when not null.
    public final long @Nullable [] openingSections;
    
    // Only accessed by the thread that runs the task.
    public boolean tolerantFrustumTestFail = false;
    
    private SodiumPortalCullInfo(
        boolean useOcclusionCulling, @Nullable SectionPos modifiedStartPoint, long @Nullable [] openingSections
    ) {
        this.useOcclusionCulling = useOcclusionCulling;
        this.modifiedStartPoint = modifiedStartPoint;
        this.openingSections = openingSections;
    }
    
    /**
     * Returns null when the outer view is being rendered.
     * Must be called on the main thread while the view that the task is for is being rendered.
     */
    public static @Nullable SodiumPortalCullInfo captureOnMainThread() {
        if (!PortalRendering.isRendering()) {
            return null;
        }
        
        Portal portal = PortalRendering.getRenderingPortal();
        
        // The original smart cull value is not used, because Sodium disables culling for a spectator inside a solid block.
        // The search starts from the opening sections, so the block at the camera position does not matter.
        boolean useOcclusionCulling = Minecraft.getInstance().smartCull
            && PortalRendering.shouldEnableSodiumCaveCulling();
        
        SectionPos modifiedStartPoint = portal.getPortalShape().getModifiedVisibleSectionIterationOrigin(
            portal, CHelper.getCurrentCameraPos()
        );
        
        long[] openingSections = null;
        if (modifiedStartPoint != null) {
            useOcclusionCulling = false;
        }
        else if (useOcclusionCulling) {
            openingSections = PortalOpeningSections.getOpeningSections(portal);
            if (openingSections == null) {
                useOcclusionCulling = false;
            }
        }
        
        return new SodiumPortalCullInfo(useOcclusionCulling, modifiedStartPoint, openingSections);
    }
}
