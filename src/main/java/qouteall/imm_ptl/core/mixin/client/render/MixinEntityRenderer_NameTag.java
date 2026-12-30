package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;

@Mixin(EntityRenderer.class)
public class MixinEntityRenderer_NameTag {
    @WrapOperation(
        method = "renderNameTag",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V"
        )
    )
    private void ip_faceNameTagToPortalCamera(
        PoseStack poseStack, Quaternionf orientation, Operation<Void> original
    ) {
        Matrix4f transformation = CrossPortalEntityRenderer.getBillboardTransformation(
            RenderSystem.getModelViewMatrix(), poseStack
        );
        if (transformation == null) {
            original.call(poseStack, orientation);
        }
        else {
            poseStack.mulPose(transformation);
        }
    }
}
