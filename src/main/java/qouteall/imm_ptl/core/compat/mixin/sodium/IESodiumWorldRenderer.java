package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
public interface IESodiumWorldRenderer {
    @Accessor("renderSectionManager")
    RenderSectionManager ip_getRenderSectionManager();
    
    @Accessor("lastCameraPos")
    Vector3d ip_getLastCameraPos();
    
    @Accessor("lastCameraPos")
    void ip_setLastCameraPos(Vector3d pos);
    
    @Accessor("lastCameraPitch")
    double ip_getLastCameraPitch();
    
    @Accessor("lastCameraPitch")
    void ip_setLastCameraPitch(double pitch);
    
    @Accessor("lastCameraYaw")
    double ip_getLastCameraYaw();
    
    @Accessor("lastCameraYaw")
    void ip_setLastCameraYaw(double yaw);
    
    @Accessor("cullMatrix")
    Matrix4f ip_getCullMatrix();
    
    @Accessor("cullMatrix")
    void ip_setCullMatrix(Matrix4f matrix);
    
    @Accessor("lastFogParameters")
    FogParameters ip_getLastFogParameters();
    
    @Accessor("lastFogParameters")
    void ip_setLastFogParameters(FogParameters fogParameters);
}
