package qouteall.imm_ptl.core.compat.sable_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Sable does not exist on 1.20.1, so these are pass-through no-ops.
 * The signatures are kept so that call sites shared with the newer branches stay identical.
 */
@Environment(EnvType.CLIENT)
public class SableClientInterface {
    
    public static void runWithTemporaryFirstPerson(Runnable task) {
        task.run();
    }
    
    public static void runWithTemporaryFirstPerson(Minecraft client, Runnable task) {
        task.run();
    }
    
    public static boolean isSableCustomCameraType(CameraType cameraType) {
        return false;
    }
    
    public static boolean isSablePlotBound(ClientLevel level, int x, int z) {
        return false;
    }
    
    public static void tickRemotePlotContainer(ClientLevel level) {
    
    }
}
