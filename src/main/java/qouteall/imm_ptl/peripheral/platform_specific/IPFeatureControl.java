package qouteall.imm_ptl.peripheral.platform_specific;

import qouteall.q_misc_util.platform.Platform;

public class IPFeatureControl {
    public static boolean isProvidedByJarInJar() {
        return Platform.get().isNestedJar(Platform.IMM_PTL_MOD_ID);
    }
    
    public static boolean enableVanillaBehaviorChangingByDefault() {
        return !isProvidedByJarInJar();
    }
}
