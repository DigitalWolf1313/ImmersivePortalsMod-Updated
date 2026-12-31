package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.EntityRenderBoundsRecorder;

import java.util.List;

/**
 * Feeds the submitted geometry into {@link EntityRenderBoundsRecorder}.
 * Custom geometry is opaque, so it does not contribute to the bounds.
 * Model parts are submitted through {@code submitModel}.
 */
@Environment(EnvType.CLIENT)
@Mixin(SubmitNodeCollection.class)
public class MixinSubmitNodeCollection {
    @WrapOperation(
        method = "submitNameTag",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lorg/joml/Quaternionfc;)V"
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
    
    @Inject(method = "submitModel", at = @At("HEAD"))
    private <S> void ip_recordModelBounds(
        Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
        int lightCoords, int overlayCoords, int tintedColor, UvMapping uvMapping,
        int outlineColor,
        CallbackInfo ci
    ) {
        if (EntityRenderBoundsRecorder.isRecording()) {
            EntityRenderBoundsRecorder.recordModel(model, state, poseStack);
        }
    }
    
    @Inject(method = "submitItem", at = @At("HEAD"))
    private void ip_recordItemBounds(
        PoseStack poseStack, ItemDisplayContext displayContext,
        int lightCoords, int overlayCoords, int outlineColor,
        int[] tintLayers, ItemQuads quads, ItemStackRenderState.FoilType foilType,
        CallbackInfo ci
    ) {
        if (EntityRenderBoundsRecorder.isRecording()) {
            EntityRenderBoundsRecorder.recordQuads(poseStack, quads.all());
        }
    }
    
    @Inject(method = "submitBlockModel", at = @At("HEAD"))
    private void ip_recordBlockModelBounds(
        PoseStack poseStack, RenderType renderType, List<BlockStateModelPart> modelParts,
        int[] tintLayers, int lightCoords, int overlayCoords, int outlineColor,
        CallbackInfo ci
    ) {
        if (EntityRenderBoundsRecorder.isRecording()) {
            EntityRenderBoundsRecorder.recordUnitCube(poseStack);
        }
    }
}
