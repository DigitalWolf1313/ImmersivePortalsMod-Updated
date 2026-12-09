package qouteall.imm_ptl.core.ducks;

public interface IEVulkanRenderPipeline {
    /**
     * Returns whether the pipeline has the stencil test that Immersive Portals controls.
     */
    boolean ip_hasStencilTest();
    
    void ip_setHasStencilTest(boolean hasStencilTest);
}
