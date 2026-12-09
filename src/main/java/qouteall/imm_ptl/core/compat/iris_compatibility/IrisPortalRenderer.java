package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.compat.IPPortingLibCompat;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalRenderInfo;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.IPGlHelper;
import qouteall.imm_ptl.core.render.IPVulkanStencil;
import qouteall.imm_ptl.core.render.IPRenderSystem;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.SecondaryFrameBuffer;
import qouteall.imm_ptl.core.render.ViewAreaRenderer;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

import java.util.List;

import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_EQUAL;
import static org.lwjgl.opengl.GL11.GL_INCR;
import static org.lwjgl.opengl.GL11.GL_KEEP;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_NO_ERROR;
import static org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_STENCIL_TEST;
import static org.lwjgl.opengl.GL11.glDisable;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL11.glStencilFunc;
import static org.lwjgl.opengl.GL11.glStencilOp;

public class IrisPortalRenderer extends PortalRenderer {
    public static final IrisPortalRenderer instance = new IrisPortalRenderer();
    
    
    private SecondaryFrameBuffer[] deferredFbs = new SecondaryFrameBuffer[0];
    
    private boolean portalRenderingNeeded = false;
    private boolean nextFramePortalRenderingNeeded = false;
    
    IrisPortalRenderer() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            for (SecondaryFrameBuffer fb : deferredFbs) {
                fb.destroy();
            }
            portalRenderingNeeded = false;
            nextFramePortalRenderingNeeded = false;
        });
        IPGlobal.PRE_GAME_RENDER_EVENT.register(this::updateNeedsPortalRendering);
    }
    
    @Override
    public boolean replaceFrameBufferClearing() {
        return false;
    }
    
    @Override
    public void prepareRendering() {
        Validate.isTrue(!PortalRendering.isRendering());
    
        // The main depth is copied into the deferred buffers with a draw, which works with any depth format.
        // The float depth-stencil format keeps the precision of the reversed depth.
        IPCGlobal.useSeparatedStencilFormat = true;
        
        if (deferredFbs.length != PortalRendering.getMaxPortalLayer() + 1) {
            for (SecondaryFrameBuffer fb : deferredFbs) {
                fb.destroy();
            }
            
            deferredFbs = new SecondaryFrameBuffer[PortalRendering.getMaxPortalLayer() + 1];
            for (int i = 0; i < deferredFbs.length; i++) {
                deferredFbs[i] = new SecondaryFrameBuffer();
            }
        }
        
        CHelper.checkGlError();
        
        for (SecondaryFrameBuffer deferredFb : deferredFbs) {
            deferredFb.prepare();
            IPPortingLibCompat.setIsStencilEnabled(deferredFb.fb, true);
            
            if (IPBackend.isVulkan()) {
                IPGlHelper.clear(deferredFb.fb, 1, 0, 1, 0, true);
                IPVulkanStencil.clearStencil(deferredFb.fb);
                continue;
            }
            
            IPGlHelper.bindWrite(deferredFb.fb, true);
            GL11.glClearColor(1, 0, 1, 0);
            GL11.glClearDepth(1);
            GL11.glClearStencil(0);
            GL11.glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT | GL_STENCIL_BUFFER_BIT);
            
            CHelper.checkGlError();
            
            IPGlHelper.unbindWrite();
        }
    
        IPPortingLibCompat.setIsStencilEnabled(client.gameRenderer.mainRenderTarget(), false);
        
        if (IPBackend.isVulkan()) {
            IPVulkanStencil.disable();
            return;
        }
        
        // Iris now use vanilla framebuffer's depth
        IPGlHelper.bindWrite(client.gameRenderer.mainRenderTarget(), false);
    }
    
    private void updateNeedsPortalRendering() {
        portalRenderingNeeded = nextFramePortalRenderingNeeded;
        nextFramePortalRenderingNeeded = false;
    }
    
    @Override
    public void onBeforeHandRendering(Matrix4f modelView) {
        doMainRenderings(modelView);
    }
    
    private void doMainRenderings(Matrix4f modelView) {
        CHelper.checkGlError();
        
        RenderTarget mcFrameBuffer = client.gameRenderer.mainRenderTarget();
        int portalLayer = PortalRendering.getPortalLayer();
        
        if (portalRenderingNeeded && IPBackend.isVulkan()) {
            // The stencil is set up first, because copying a depth-stencil texture also copies its depth.
            initStencilForLayer(portalLayer);
            
            // The deferred buffer has stencil bits but the main target does not, so the depth is copied with a draw.
            IPIrisHelper.copyDepthAcrossFormats(mcFrameBuffer, deferredFbs[portalLayer].fb);
            
            IPVulkanStencil.setLimitation(portalLayer);
            MyRenderHelper.drawScreenFrameBufferTo(
                mcFrameBuffer, deferredFbs[portalLayer].fb, false, true
            );
            IPVulkanStencil.disable();
        }
        else if (portalRenderingNeeded) {
            CHelper.doCheckGlError();
            
            // The deferred buffer has stencil bits but the main target does not, so their depth formats differ.
            IPIrisHelper.copyDepthAcrossFormats(mcFrameBuffer, deferredFbs[portalLayer].fb);
            
            int errorCode = GL11.glGetError();
            if (errorCode != GL_NO_ERROR) {
                IPGlobal.renderMode = IPGlobal.RenderMode.compatibility;
                CHelper.printChat("[Immersive Portals]" +
                    "Switched to compatibility portal rendering mode." +
                    " Portal-in-portal wont' be rendered");
            }
            
            initStencilForLayer(portalLayer);
            
            IPGlHelper.bindWrite(deferredFbs[portalLayer].fb, true);
            
            glEnable(GL_STENCIL_TEST);
            glStencilFunc(GL_EQUAL, portalLayer, 0xFF);
            glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP);
            
            // draw from mc fb into deferred fb within stencil
            MyRenderHelper.drawScreenFrameBufferTo(
                mcFrameBuffer, deferredFbs[portalLayer].fb, false, true
            );
            
            glDisable(GL_STENCIL_TEST);
            
            IPGlHelper.unbindWrite();
            
            IPGlHelper.bindWrite(mcFrameBuffer, false);
        }
        
        renderPortals(modelView);
        
        if (portalLayer == 0) {
            finish();
        }
        
        IPGlHelper.bindWrite(mcFrameBuffer, true);
    }
    
    
    @Override
    public void onHandRenderingEnded() {
    
    }
    
    private void initStencilForLayer(int portalLayer) {
        if (IPBackend.isVulkan()) {
            if (portalLayer == 0) {
                IPVulkanStencil.clearStencil(deferredFbs[0].fb);
            }
            else {
                // The depth and color of this layer are overwritten afterwards, only the stencil is needed.
                RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                    deferredFbs[portalLayer - 1].fb.getDepthTexture(), deferredFbs[portalLayer].fb.getDepthTexture(),
                    0, 0, 0, 0, 0, deferredFbs[0].fb.width, deferredFbs[0].fb.height
                );
            }
            return;
        }
        
        if (portalLayer == 0) {
            IPGlHelper.bindWrite(deferredFbs[portalLayer].fb, true);
            GL11.glClearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
        }
        else {
            CHelper.checkGlError();
            
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, IPGlHelper.getFbo(deferredFbs[portalLayer - 1].fb));
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, IPGlHelper.getFbo(deferredFbs[portalLayer].fb));
            
            GL30.glBlitFramebuffer(
                0, 0, deferredFbs[0].fb.width, deferredFbs[0].fb.height,
                0, 0, deferredFbs[0].fb.width, deferredFbs[0].fb.height,
                GL_STENCIL_BUFFER_BIT, GL_NEAREST
            );
            
            CHelper.checkGlError();
        }
    }
    
    @Override
    public void onBeforeTranslucentRendering(Matrix4f modelView) {
    
    }
    
    
    @Override
    public void finishRendering() {
    
    }
    
    private void finish() {
        if (!IPBackend.isVulkan()) {
            IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALL);
        }
        
        if (RenderStates.getRenderedPortalNum() == 0) {
            return;
        }
        
        if (!portalRenderingNeeded) {
            return;
        }
        
        RenderTarget mainFrameBuffer = client.gameRenderer.mainRenderTarget();
        IPGlHelper.bindWrite(mainFrameBuffer, true);
        
        MyRenderHelper.drawScreenFrameBuffer(deferredFbs[0].fb, false, true);
        
        CHelper.checkGlError();
    }
    
    protected void doRenderPortal(Portal portal, Matrix4f modelView) {
        nextFramePortalRenderingNeeded = true;
        
        if (!portalRenderingNeeded) {
            return;
        }
        
        //reset projection matrix
//        client.gameRenderer.loadProjectionMatrix(RenderStates.basicProjectionMatrix);
        
        //write to deferred buffer
        if (!tryRenderViewAreaInDeferredBufferAndIncreaseStencil(portal, modelView)) {
            return;
        }
        
        PortalRendering.pushPortalLayer(portal);
        
        // this is important
        IPGlHelper.bindWrite(client.gameRenderer.mainRenderTarget(), true);
        
        renderPortalContent(portal);
        
        int innerLayer = PortalRendering.getPortalLayer();
        
        PortalRendering.popPortalLayer();
        
        int outerLayer = PortalRendering.getPortalLayer();
        
        if (IPBackend.isVulkan()) {
            if (innerLayer <= PortalRendering.getMaxPortalLayer()) {
                IPVulkanStencil.setLimitation(innerLayer);
                MyRenderHelper.drawScreenFrameBufferTo(
                    deferredFbs[innerLayer].fb,
                    deferredFbs[outerLayer].fb,
                    false,
                    false
                );
            }
            
            clampStencil(outerLayer);
            return;
        }
        
        if (innerLayer > PortalRendering.getMaxPortalLayer()) {
            return;
        }
        
        IPGlHelper.bindWrite(deferredFbs[outerLayer].fb, true);
        
        glEnable(GL_STENCIL_TEST);
        glStencilFunc(GL_EQUAL, innerLayer, 0xFF);
        glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP);
        
        MyRenderHelper.drawScreenFrameBufferTo(
            deferredFbs[innerLayer].fb,
            deferredFbs[outerLayer].fb,
            false,
            false
        );
        
        glDisable(GL_STENCIL_TEST);
        
        IPGlHelper.unbindWrite();
    }
    
    private boolean tryRenderViewAreaInDeferredBufferAndIncreaseStencil(
        Portal portal, Matrix4f modelView
    ) {
        
        int portalLayer = PortalRendering.getPortalLayer();
        
        if (IPBackend.isVulkan()) {
            // The stencil of this layer is restored by clampStencil after each portal.
            IPVulkanStencil.setLimitation(portalLayer);
            
            boolean visible = PortalRenderInfo.renderAndDecideVisibility(portal, () -> {
                ViewAreaRenderer.renderPortalArea(
                    portal, Vec3.ZERO,
                    modelView,
                    IPRenderSystem.getProjectionMatrix(),
                    true, true, true, true,
                    deferredFbs[portalLayer].fb, false, IPVulkanStencil.StencilMode.INCREMENT
                );
            });
            
            IPVulkanStencil.disable();
            return visible;
        }
        
        initStencilForLayer(portalLayer);
        
        IPGlHelper.bindWrite(deferredFbs[portalLayer].fb, true);
        
        GL11.glEnable(GL_STENCIL_TEST);
        GL11.glStencilFunc(GL11.GL_EQUAL, portalLayer, 0xFF);
        GL11.glStencilOp(GL_KEEP, GL_KEEP, GL_INCR);
        
        IPGlHelper.gsm()._enableDepthTest();
        
        boolean result = PortalRenderInfo.renderAndDecideVisibility(portal, () -> {
            ViewAreaRenderer.renderPortalArea(
                portal, Vec3.ZERO,
                modelView,
                IPRenderSystem.getProjectionMatrix(),
                true, true, true, true,
                deferredFbs[portalLayer].fb
            );
        });
        
        GL11.glDisable(GL_STENCIL_TEST);
        
        return result;
    }
    
    /**
     * Sets the stencil values above the given value back to it in the deferred buffer of that layer.
     * This undoes the increments of the view area of a portal, so the next portal starts from the same stencil.
     */
    private void clampStencil(int layer) {
        IPVulkanStencil.setLimitation(layer);
        MyRenderHelper.renderScreenTriangle(
            deferredFbs[layer].fb, false, false, false, IPVulkanStencil.StencilMode.CLAMP
        );
        IPVulkanStencil.disable();
    }
    
    @Override
    public void invokeWorldRendering(
        WorldRenderInfo worldRenderInfo
    ) {
        
        IrisTemporalContext.renderWorld(worldRenderInfo);
    }
    
    @Override
    public void renderPortalInEntityRenderer(Portal portal) {
    
    }
    
    protected void renderPortals(Matrix4f modelView) {
        List<Portal> portalsToRender = getPortalsToRender(modelView);
    
        for (Portal portal : portalsToRender) {
            doRenderPortal(portal, modelView);
        }
    }
}
