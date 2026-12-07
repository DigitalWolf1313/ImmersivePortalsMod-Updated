package qouteall.imm_ptl.core.ducks;

public interface IEVulkanRenderPipeline {
    /**
     * Returns the handle of the variant for depth-stencil targets, or zero when there is none.
     */
    long ip_getStencilPipeline();
    
    void ip_setStencilPipeline(long handle);
}
