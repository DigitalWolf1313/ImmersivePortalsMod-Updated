package qouteall.imm_ptl.core.render.renderer;

import qouteall.imm_ptl.core.render.IPBackend;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.compat.IPPortingLibCompat;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.IPGlHelper;
import qouteall.imm_ptl.core.render.IPRenderSystem;
import qouteall.imm_ptl.core.render.IPVulkanOcclusion;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.PortalFogOverlay;
import qouteall.imm_ptl.core.render.QueryManager;
import qouteall.imm_ptl.core.render.SecondaryFrameBuffer;
import qouteall.imm_ptl.core.render.ViewAreaRenderer;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.List;

public class RendererUsingFrameBuffer extends PortalRenderer {
    
    private SecondaryFrameBuffer[] secondaryFrameBuffers = new SecondaryFrameBuffer[]{
        new SecondaryFrameBuffer()
    };
    
    public RendererUsingFrameBuffer() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            for (SecondaryFrameBuffer fb : secondaryFrameBuffers) {
                fb.destroy();
            }
        });
    }
    
    @Override
    public void onBeforeTranslucentRendering(Matrix4f modelView) {
        renderPortals(modelView);
    }
    
    @Override
    public void onHandRenderingEnded() {
    
    }
    
    @Override
    public void finishRendering() {
    
    }
    
    @Override
    public void prepareRendering() {
        // when Portal Recursion in Compatibility mode rendering is on, keep one buffer per possible
        // recursion depth. when it's off, collapse back down to a single buffer
        // (the original behavior).
        int requiredBufferCount = IPGlobal.PortalRecursionInCompatibilityMode ?
            (PortalRendering.getMaxPortalLayer() + 1) : 1;
        
        if (secondaryFrameBuffers.length != requiredBufferCount) {
            for (SecondaryFrameBuffer fb : secondaryFrameBuffers) {
                fb.destroy();
            }
            
            secondaryFrameBuffers = new SecondaryFrameBuffer[requiredBufferCount];
            for (int i = 0; i < requiredBufferCount; i++) {
                secondaryFrameBuffers[i] = new SecondaryFrameBuffer();
            }
        }
        
        secondaryFrameBuffers[0].prepare();
        
        IPGlHelper.bindWrite(client.gameRenderer.mainRenderTarget(), false);

        if (!IPBackend.isVulkan()) {
            IPGlHelper.gsm()._enableDepthTest();
            
            GL11.glDisable(GL11.GL_STENCIL_TEST);
        }
        
        IPPortingLibCompat.setIsStencilEnabled(client.gameRenderer.mainRenderTarget(), false);
//        ((IEFrameBuffer) client.gameRenderer.mainRenderTarget()).setIsStencilBufferEnabledAndReload(false);
    }
    
    protected void doRenderPortal(
        Portal portal,
        Matrix4f modelView,
        PortalFogOverlay.FogState fog
    ) {
        int portalLayer = PortalRendering.getPortalLayer();
        
        if (portalLayer > 0) {
            if (!IPGlobal.PortalRecursionInCompatibilityMode) {
                //only support one-layer portal unless the Portal Recursion in Compatibility mode toggle is enabled
                return;
            }
            
            if (portalLayer >= secondaryFrameBuffers.length) {
                // deeper than the buffers we allocated for (should track
                // PortalRendering.getMaxPortalLayer(), so this shouldn't normally trigger)
                return;
            }
        }
        
        if (!testShouldRenderPortal(portal, modelView)) {
            return;
        }
        
        PortalRendering.pushPortalLayer(portal);
        
        RenderTarget oldFrameBuffer = client.gameRenderer.mainRenderTarget();
        
        SecondaryFrameBuffer secondaryFrameBuffer = secondaryFrameBuffers[portalLayer];
        secondaryFrameBuffer.prepare();
        
        ((IEMinecraftClient) client).ip_setFrameBuffer(secondaryFrameBuffer.fb);
        IPGlHelper.bindWrite(secondaryFrameBuffer.fb, true);
        
        IPGlHelper.clearPortalView(secondaryFrameBuffer.fb);
        
        renderPortalContent(portal);
        
        ((IEMinecraftClient) client).ip_setFrameBuffer(oldFrameBuffer);
        IPGlHelper.bindWrite(oldFrameBuffer, true);
        
        PortalRendering.popPortalLayer();
        
        CHelper.enableDepthClamp();
        renderSecondBufferIntoMainBuffer(portal, modelView, secondaryFrameBuffer);
        CHelper.disableDepthClamp();
        
        PortalFogOverlay.render(portal, modelView, fog);
        
        MyRenderHelper.debugFramebufferDepth();
    }
    
    @Override
    public void renderPortalInEntityRenderer(Portal portal) {
        //nothing
    }
    
    @Override
    public boolean replaceFrameBufferClearing() {
        return false;
    }
    
    private boolean testShouldRenderPortal(
        Portal portal,
        Matrix4f modelView
    ) {
        FrontClipping.updateInnerClipping(modelView);
        
        Runnable renderArea = () -> {
            ViewAreaRenderer.renderPortalArea(
                portal, Vec3.ZERO,
                modelView,
                IPRenderSystem.getProjectionMatrix(),
                true, true,
                true, true
            );
        };
        
        if (IPBackend.isVulkan()) {
            return IPVulkanOcclusion.renderAndDecideVisibility(portal, renderArea);
        }
        return QueryManager.renderAndGetDoesAnySamplePass(renderArea);
    }
    
    private void renderSecondBufferIntoMainBuffer(
        Portal portal, Matrix4f modelView, SecondaryFrameBuffer secondaryFrameBuffer
    ) {
        MyRenderHelper.drawPortalAreaWithFramebuffer(
            portal,
            secondaryFrameBuffer.fb,
            modelView,
            IPRenderSystem.getProjectionMatrix()
        );
    }
    
    protected void renderPortals(Matrix4f modelView) {
        List<Portal> portalsToRender = getPortalsToRender(modelView);
        PortalFogOverlay.FogState fog = PortalFogOverlay.capture();
        
        for (Portal portal : portalsToRender) {
            doRenderPortal(portal, modelView, fog);
        }
    }
}
