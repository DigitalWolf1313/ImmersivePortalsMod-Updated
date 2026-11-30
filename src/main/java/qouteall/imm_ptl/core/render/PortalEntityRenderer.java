package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.mc_utils.WireRenderingHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Environment(EnvType.CLIENT)
public class PortalEntityRenderer extends EntityRenderer<Portal, PortalEntityRenderer.PortalRenderState> {
    public static class PortalRenderState extends EntityRenderState {
        public Portal portal;
    }
    
    public PortalEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }
    
    @Override
    public void submit(
        PortalRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera
    ) {
        Portal portal = state.portal;
        IPCGlobal.renderer.renderPortalInEntityRenderer(portal);
        
        if (OverlayRendering.shouldRenderOverlay(portal)) {
            OverlayRendering.onRenderPortalEntity(portal, poseStack);
        }
        
        if (IPGlobal.debugRenderPortalShapeMesh && !PortalRendering.isRendering()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, consumer) -> {
                PoseStack debugStack = new PoseStack();
                debugStack.last().pose().set(pose.pose());
                debugStack.last().normal().set(pose.normal());
                WireRenderingHelper.renderPortalShapeMeshDebug(debugStack, consumer, portal);
            });
        }
        
        super.submit(state, poseStack, collector, camera);
    }
    
    @Override
    public PortalRenderState createRenderState() {
        return new PortalRenderState();
    }
    
    @Override
    public void extractRenderState(Portal portal, PortalRenderState state, float partialTick) {
        super.extractRenderState(portal, state, partialTick);
        state.portal = portal;
    }
}
