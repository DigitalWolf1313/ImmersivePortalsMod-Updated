package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import qouteall.imm_ptl.core.portal.LoadingIndicatorEntity;

public class LoadingIndicatorRenderer extends EntityRenderer<LoadingIndicatorEntity, EntityRenderState> {
    public LoadingIndicatorRenderer(EntityRendererProvider.Context context) {
        super(context);
    }
    
    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }
    
    @Override
    public void submit(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
//        String[] splited = entity_1.getText().getString().split("\n");
//        for (int i = 0; i < splited.length; i++) {
//            matrixStack_1.push();
//            matrixStack_1.translate(0, -i * 0.25 - 0.5, 0);
//            this.renderLabelIfPresent(
//                entity_1,
//                new LiteralText(splited[i]),
//                matrixStack_1,
//                vertexConsumerProvider_1,
//                int_1
//            );
//            matrixStack_1.pop();
//        }
    }
}
