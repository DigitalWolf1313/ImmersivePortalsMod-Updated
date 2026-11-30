package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public interface IECamera {
    void ip_resetState(Vec3 pos, ClientLevel currWorld);
    
    void portal_setPos(Vec3 pos);

    void ip_copyRotation(Camera camera);
    
    /**
     * Copies the field of view modifiers that are otherwise only advanced by the camera tick.
     * A camera that is never ticked has a zero modifier, which gives a zero field of view.
     */
    void ip_copyFovModifiers(Camera camera);
    
    float ip_getFovModifier();
    
    float ip_getOldFovModifier();
    
    float ip_getCameraY();
    
    float ip_getLastCameraY();
    
    void ip_setCameraY(float cameraY, float lastCameraY);
    
    void portal_setFocusedEntity(Entity arg);
}
