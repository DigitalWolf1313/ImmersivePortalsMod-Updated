package qouteall.imm_ptl.core.ducks;

public interface IEVulkanGpuTextureView {
    /**
     * Returns the depth-only image view of a depth-stencil texture, or zero for other textures.
     */
    long ip_getDepthSampleView();
}
