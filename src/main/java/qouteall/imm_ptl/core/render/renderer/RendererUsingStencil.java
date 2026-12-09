package qouteall.imm_ptl.core.render.renderer;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.compat.IPPortingLibCompat;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalRenderInfo;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.GuiPortalRendering;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.IPGlHelper;
import qouteall.imm_ptl.core.render.IPVulkanStencil;
import qouteall.imm_ptl.core.render.IPRenderSystem;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.PortalFogOverlay;
import qouteall.imm_ptl.core.render.ViewAreaRenderer;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.List;

import static org.lwjgl.opengl.GL11.GL_ALWAYS;
import static org.lwjgl.opengl.GL11.GL_DEPTH_FUNC;
import static org.lwjgl.opengl.GL11.GL_EQUAL;
import static org.lwjgl.opengl.GL11.GL_INCR;
import static org.lwjgl.opengl.GL11.GL_KEEP;
import static org.lwjgl.opengl.GL11.GL_LESS;
import static org.lwjgl.opengl.GL11.GL_REPLACE;
import static org.lwjgl.opengl.GL11.GL_STENCIL_TEST;

public class RendererUsingStencil extends PortalRenderer {
    
    
    @Override
    public boolean replaceFrameBufferClearing() {
        boolean skipClearing = PortalRendering.isRendering() || GuiPortalRendering.isRendering();
        if (skipClearing) {
            if (WorldRenderInfo.getTopRenderInfo().doRenderSky) {
                if (IPBackend.isVulkan()) {
                    MyRenderHelper.renderScreenTriangle(FogRendererContext.getCurrentFogColor.get());
                }
                else {
                    IPGlHelper.gsm()._depthMask(false);
                    MyRenderHelper.renderScreenTriangle(FogRendererContext.getCurrentFogColor.get());
                    IPGlHelper.gsm()._depthMask(true);
                }
            }
        }
        return skipClearing;
    }
    
    @Override
    public void onBeforeTranslucentRendering(Matrix4f modelView) {
        doPortalRendering(modelView);
    }
    
    protected void doPortalRendering(Matrix4f modelView) {
        // NOTE do not use glDisable(GL_DEPTH_TEST),
        // use GlStateManager.disableDepthTest() instead
        // because GlStateManager will cache its state.
        // Do not make its cache not synchronized
        if (!IPBackend.isVulkan()) {
            IPGlHelper.gsm()._enableDepthTest();
            IPGlHelper.gsm()._depthMask(true);
        }
        
        Profiler.get().popPush("render_portal_total");
        renderPortals(modelView);
        if (PortalRendering.isRendering()) {
            setStencilStateForWorldRendering();
        }
        else {
            // don't do it in finishRendering()
            // as it will render outer world's transparent things later
            myFinishRendering();
        }
    }
    
    protected void renderPortals(Matrix4f modelView) {
        List<Portal> portalsToRender = getPortalsToRender(modelView);
        PortalFogOverlay.FogState fog = PortalFogOverlay.capture();
        
        for (Portal portal : portalsToRender) {
            doRenderPortal(portal, modelView, fog);
        }
    }
    
    @Override
    public void onHandRenderingEnded() {
        //nothing
    }
    
    @Override
    public void prepareRendering() {
        if (!IPPortingLibCompat.getIsStencilEnabled(client.gameRenderer.mainRenderTarget())) {
            IPPortingLibCompat.setIsStencilEnabled(client.gameRenderer.mainRenderTarget(), true);
        }
        
        if (IPBackend.isVulkan()) {
            IPVulkanStencil.clearStencil(client.gameRenderer.mainRenderTarget());
            IPVulkanStencil.disable();
            return;
        }
        
        IPGlHelper.bindWrite(client.gameRenderer.mainRenderTarget(), false);
        
        GL11.glClearStencil(0);
        GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
        
        IPGlHelper.gsm()._enableDepthTest();
        GL11.glEnable(GL_STENCIL_TEST);
        
    }
    
    @Override
    public void finishRendering() {
        //nothing
    }
    
    private void myFinishRendering() {
        if (IPBackend.isVulkan()) {
            IPVulkanStencil.disable();
            return;
        }
        
        GL11.glStencilFunc(GL_ALWAYS, 2333, 0xFF);
        GL11.glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP);
        
        GL11.glDisable(GL_STENCIL_TEST);
        IPGlHelper.gsm()._enableDepthTest();
    }
    
    protected void doRenderPortal(
        Portal portal,
        Matrix4f modelView,
        PortalFogOverlay.FogState fog
    ) {
        if (shouldSkipRenderingInsideFuseViewPortal(portal)) {
            return;
        }
        
        int outerPortalStencilValue = PortalRendering.getPortalLayer();
        
        Profiler.get().push("render_view_area");
        
        boolean anySamplePassed = PortalRenderInfo.renderAndDecideVisibility(portal, () -> {
            renderPortalViewAreaToStencil(portal, modelView);
        });
        
        Profiler.get().pop();
        
        if (!anySamplePassed) {
            setStencilStateForWorldRendering();
            return;
        }
        
        PortalRendering.pushPortalLayer(portal);
        
        int thisPortalStencilValue = outerPortalStencilValue + 1;
        
        if (!portal.isFuseView()) {
            Profiler.get().push("clear_depth_of_view_area");
            clearDepthOfThePortalViewArea(portal);
            Profiler.get().pop();
        }
        
        setStencilStateForWorldRendering();
        
        renderPortalContent(portal);
        
        PortalRendering.popPortalLayer();
        // pop portal layer before restoring depth, for clipping, see ViewAreaRenderer
        
        if (!portal.isFuseView()) {
            restoreDepthOfPortalViewArea(portal, modelView, thisPortalStencilValue);
            PortalFogOverlay.render(portal, modelView, fog);
        }
        
        clampStencilValue(outerPortalStencilValue);
    }
    
    @Override
    public void renderPortalInEntityRenderer(Portal portal) {
        //nothing
    }
    
    private void renderPortalViewAreaToStencil(
        Portal portal, Matrix4f modelView
    ) {
        int outerPortalStencilValue = PortalRendering.getPortalLayer();
        
        if (IPBackend.isVulkan()) {
            // The stencil increment is baked into the pipeline, only the reference is dynamic.
            IPVulkanStencil.setLimitation(outerPortalStencilValue);
            
            FrontClipping.updateInnerClipping(modelView);
            
            ViewAreaRenderer.renderPortalArea(
                portal, Vec3.ZERO,
                modelView,
                IPRenderSystem.getProjectionMatrix(),
                true, true,
                true, true,
                false, IPVulkanStencil.StencilMode.INCREMENT
            );
            return;
        }
        
        //is the mask here different from the mask of glStencilMask?
        GL11.glStencilFunc(GL_EQUAL, outerPortalStencilValue, 0xFF);
        
        //if stencil and depth test pass, the data in stencil buffer will increase by 1
        GL11.glStencilOp(GL_KEEP, GL_KEEP, GL_INCR);
        //NOTE about GL_INCR:
        //if multiple triangles occupy the same pixel and passed stencil and depth tests,
        //its stencil value will still increase by one
        
        GL11.glStencilMask(0xFF);
        
        // update it before pushing
        FrontClipping.updateInnerClipping(modelView);
        
        ViewAreaRenderer.renderPortalArea(
            portal, Vec3.ZERO,
            modelView,
            IPRenderSystem.getProjectionMatrix(),
            true, true,
            true, true
        );
    }
    
    private void clearDepthOfThePortalViewArea(
        Portal portal
    ) {
        if (IPBackend.isVulkan()) {
            setStencilStateForWorldRendering();
            
            // The triangle has a clip depth of zero, which is the farthest depth because the depth is reversed.
            MyRenderHelper.renderScreenTriangle(false, true, false);
            return;
        }
        
        IPGlHelper.gsm()._enableDepthTest();
        IPGlHelper.gsm()._depthMask(true);
        
        setStencilStateForWorldRendering();
        
        //do not manipulate color buffer
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_NONE);
        
        //save the state
        int originalDepthFunc = GL11.glGetInteger(GL_DEPTH_FUNC);
        
        //always passes depth test
        GL11.glDepthFunc(GL_ALWAYS);
        
        // The depth is reversed, so a depth of 0 is the furthest.
        GL11.glDepthRange(0, 0);
        
        MyRenderHelper.renderScreenTriangle(false, true, false);
        
        //retrieve the state
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALL);
        GL11.glDepthFunc(originalDepthFunc);
        GL11.glDepthRange(0, 1);
    }
    
    protected void restoreDepthOfPortalViewArea(
        Portal portal, Matrix4f modelView,
        int portalStencilValue
    ) {
        setStencilLimitation(portalStencilValue);
        
        if (IPBackend.isVulkan()) {
            ViewAreaRenderer.renderPortalArea(
                portal, Vec3.ZERO,
                modelView,
                IPRenderSystem.getProjectionMatrix(),
                false, false,
                true, true,
                true, IPVulkanStencil.StencilMode.NONE
            );
            return;
        }
        
        int originalDepthFunc = GL11.glGetInteger(GL_DEPTH_FUNC);
        
        GL11.glDepthFunc(GL_ALWAYS);
        
        ViewAreaRenderer.renderPortalArea(
            portal, Vec3.ZERO,
            modelView,
            IPRenderSystem.getProjectionMatrix(),
            false, false,
            true,
            true // important: should clip, otherwise depth will be abnormal when viewing scale box from inside in portal
        );
        
        GL11.glDepthFunc(originalDepthFunc);
    }
    
    public static void clampStencilValue(
        int maximumValue
    ) {
        if (IPBackend.isVulkan()) {
            // The replace operation is baked into the pipeline, and it writes the reference.
            IPVulkanStencil.setLimitation(maximumValue);
            MyRenderHelper.renderScreenTriangle(false, false, false, IPVulkanStencil.StencilMode.CLAMP);
            return;
        }
        
        IPGlHelper.gsm()._depthMask(true);
        
        //NOTE GL_GREATER means ref > stencil
        //GL_LESS means ref < stencil
        
        //pass if the stencil value is greater than the maximum value
        GL11.glStencilFunc(GL_LESS, maximumValue, 0xFF);
        
        //if stencil test passed, encode the stencil value
        GL11.glStencilOp(GL_KEEP, GL_REPLACE, GL_REPLACE);
        
        //do not manipulate the depth buffer
        IPGlHelper.gsm()._depthMask(false);
        
        //do not manipulate the color buffer
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_NONE);
        
        IPGlHelper.gsm()._disableDepthTest();
        
        MyRenderHelper.renderScreenTriangle(false, false, false);
        
        IPGlHelper.gsm()._depthMask(true);
        
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALL);
        
        IPGlHelper.gsm()._enableDepthTest();
    }
    
    private void setStencilStateForWorldRendering() {
        int thisPortalStencilValue = PortalRendering.getPortalLayer();
        
        setStencilLimitation(thisPortalStencilValue);
    }
    
    public static void setStencilLimitation(int stencilValue) {
        if (IPBackend.isVulkan()) {
            IPVulkanStencil.setLimitation(stencilValue);
            return;
        }
        
        //draw content in the mask
        GL11.glStencilFunc(GL_EQUAL, stencilValue, 0xFF);
        
        //do not manipulate stencil buffer now
        GL11.glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP);
    }
    
    public static boolean shouldSkipRenderingInsideFuseViewPortal(Portal portal) {
        if (!PortalRendering.isRendering()) {
            return false;
        }
        
        Portal renderingPortal = PortalRendering.getRenderingPortal();
        
        if (!renderingPortal.isFuseView()) {
            return false;
        }
        
        Vec3 cameraPos = CHelper.getCurrentCameraPos();
        
        Vec3 transformedCameraPos = portal
            .transformPoint(renderingPortal.transformPoint(cameraPos));
        
        // roughly test whether they are reverse portals
        return cameraPos.distanceToSqr(transformedCameraPos) < 0.1;
    }
}
