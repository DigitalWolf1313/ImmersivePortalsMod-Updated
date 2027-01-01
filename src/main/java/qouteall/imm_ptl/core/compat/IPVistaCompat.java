package qouteall.imm_ptl.core.compat;

import net.mehvahdjukaar.vista.api.VistaClientApi;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.q_misc_util.my_util.MyTaskList;

// This class must load without Vista, and even passing a value as a Vista type makes the verifier load that type.
public class IPVistaCompat {
    
    private static boolean isVistaLoaded = false;
    
    public static void init() {
        isVistaLoaded = true;
        
        // The last registered renderer is the outermost one, and Vista's own wrappers must see the switched world.
        // Registering on the first tick is late enough for Vista to have registered its wrappers.
        IPGlobal.CLIENT_TASK_LIST.addTask(MyTaskList.oneShotTask(IPVistaViewRenderer::register));
    }
    
    public static boolean isViewFinderActive() {
        return isVistaLoaded && VistaClientApi.isUsingViewFinder();
    }
}
