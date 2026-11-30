package qouteall.imm_ptl.core.compat.sodium_compatibility;

import java.util.List;
import java.util.UUID;

public interface IESodiumRenderSectionManager {
    /**
     * Returns the context of the portal view with the given portal path.
     * The same context is returned in later frames, so the view keeps its own culling state.
     */
    SodiumRenderingContext ip_acquireContext(List<UUID> portalPath, int renderDistance);
    
    void ip_swapContext(SodiumRenderingContext context);
    
    /**
     * Makes the search results of the portal view with the given path the results of the main view.
     * Does nothing when no such view exists.
     */
    void ip_adoptPortalViewResults(List<UUID> portalPath);
    
    /**
     * Makes the search results of the main view the results of the portal view with the given path.
     * Creates the portal view when it does not exist.
     */
    void ip_stashMainViewAsPortalView(List<UUID> portalPath);
}
