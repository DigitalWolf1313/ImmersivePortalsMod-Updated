package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;

@Mixin(NameTagFeatureRenderer.Storage.class)
public class MixinNameTagFeatureRenderer {
    @WrapOperation(
        method = "add",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"
        )
    )
    private void ip_faceNameTagToPortalCamera(
        PoseStack poseStack, Quaternionfc orientation, Operation<Void> original,
        @Local(argsOnly = true) CameraRenderState camera
    ) {
        Matrix4f transformation = CrossPortalEntityRenderer.getBillboardTransformation(
            camera.viewRotationMatrix, poseStack
        );
        if (transformation == null) {
            original.call(poseStack, orientation);
        }
        else {
            poseStack.mulPose(transformation);
        }
    }
}
