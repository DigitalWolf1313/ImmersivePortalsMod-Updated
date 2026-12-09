package qouteall.imm_ptl.core.ducks;

import com.mojang.renderpearl.api.textures.GpuTexture;

public interface IEVulkanCommandEncoder {
    /**
     * Clears the stencil aspect of the texture to zero and keeps its depth.
     * No render pass may be open.
     */
    void ip_clearStencil(GpuTexture depthStencilTexture);
}
