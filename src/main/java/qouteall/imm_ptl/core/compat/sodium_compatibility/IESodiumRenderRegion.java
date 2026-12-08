package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;

public interface IESodiumRenderRegion {
    /**
     * Clears the cached draw batches of every portal layer of the region.
     */
    void ip_clearAllPortalBatches();
    
    /**
     * Clears the cached draw batches of the given pass in every portal layer of the region.
     */
    void ip_clearPortalBatchFor(TerrainRenderPass pass);
}
