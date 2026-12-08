package qouteall.imm_ptl.core.ducks;

public interface IEVulkanDevice {
    /**
     * Returns whether the device was created with the depth clamp feature.
     */
    boolean ip_isDepthClampEnabled();
    
    /**
     * Returns whether the device was created with the extended dynamic state feature.
     */
    boolean ip_isDynamicFrontFaceEnabled();
}
