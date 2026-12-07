package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import qouteall.q_misc_util.Helper;

/**
 * Tells which graphics backend the game renders with.
 * Raw OpenGL calls are only valid on the OpenGL backend, so they must check this first.
 */
public class IPBackend {
    private static final int UNKNOWN = 0;
    private static final int OPENGL = 1;
    private static final int VULKAN = 2;
    
    private static int backend = UNKNOWN;
    
    /**
     * Returns false while the device does not exist yet, and does not remember that answer.
     */
    public static boolean isVulkan() {
        if (backend == UNKNOWN) {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) {
                return false;
            }
            
            Object backendObject = device instanceof FrontendGpuDevice frontend ? frontend.backend : device;
            boolean vulkan = backendObject.getClass().getName().contains(".vulkan.");
            backend = vulkan ? VULKAN : OPENGL;
            Helper.LOGGER.info("Immersive Portals detected the {} graphics backend", vulkan ? "Vulkan" : "OpenGL");
        }
        
        return backend == VULKAN;
    }
}
