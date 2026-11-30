package qouteall.imm_ptl.core.mixin.client.render.isometric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.Projection;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.TransformationManager;

@Mixin(Camera.class)
public class MixinGameRenderer_Isometric {
    // The level projection matrix reaches the renderer through the camera render state.
    @WrapOperation(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;getMatrix(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;"
        )
    )
    private Matrix4f onGetProjectionMatrix(Projection projection, Matrix4f dest, Operation<Matrix4f> original) {
        if (TransformationManager.isIsometricView) {
            return dest.set(TransformationManager.getIsometricProjection());
        }
        return original.call(projection, dest);
    }
}
