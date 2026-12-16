package qouteall.imm_ptl.core.compat;

import qouteall.q_misc_util.platform.Platform;
import qouteall.imm_ptl.core.compat.sable_compatibility.IPSableIntegration;
import qouteall.q_misc_util.Helper;

public class IPSableCompat {

    public static boolean isSablePresent = false;
    public static boolean isIPSablePresent = false;

    public static void init() {
        if (Platform.get().isModLoaded("sable")) {
            Helper.LOGGER.info("sable is present");
            isSablePresent = true;
        }

        if (IPSableIntegration.isIPSablePresent()) {
            Helper.LOGGER.info("IPSable is present");
            isIPSablePresent = true;
        }
    }
}