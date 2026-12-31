package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import qouteall.imm_ptl.core.render.IPTesselator;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.my_util.TriangleConsumer;

import java.util.Objects;

public class ViewAreaRenderer {
    
    public static void renderPortalArea(
        Portal portal, Vec3 fogColor,
        Matrix4f modelViewMatrix, Matrix4f projectionMatrix,
        boolean doFaceCulling, boolean doModifyColor,
        boolean doModifyDepth, boolean doClip
    ) {
        renderPortalArea(
            portal, fogColor, modelViewMatrix, projectionMatrix,
            doFaceCulling, doModifyColor, doModifyDepth, doClip,
            Minecraft.getInstance().gameRenderer.mainRenderTarget()
        );
    }
    
    /**
     * Draws into the main render target.
     * The depth-always mode and the stencil mode only apply on Vulkan.
     */
    public static void renderPortalArea(
        Portal portal, Vec3 fogColor,
        Matrix4f modelViewMatrix, Matrix4f projectionMatrix,
        boolean doFaceCulling, boolean doModifyColor,
        boolean doModifyDepth, boolean doClip,
        boolean depthAlways, IPVulkanStencil.StencilMode stencilMode
    ) {
        renderPortalArea(
            portal, fogColor, modelViewMatrix, projectionMatrix,
            doFaceCulling, doModifyColor, doModifyDepth, doClip,
            Minecraft.getInstance().gameRenderer.mainRenderTarget(), depthAlways, stencilMode
        );
    }
    
    public static void renderPortalArea(
        Portal portal, Vec3 fogColor,
        Matrix4f modelViewMatrix, Matrix4f projectionMatrix,
        boolean doFaceCulling, boolean doModifyColor,
        boolean doModifyDepth, boolean doClip,
        RenderTarget target
    ) {
        renderPortalArea(
            portal, fogColor, modelViewMatrix, projectionMatrix,
            doFaceCulling, doModifyColor, doModifyDepth, doClip,
            target, false, IPVulkanStencil.StencilMode.NONE
        );
    }
    
    /**
     * The depth-always mode and the stencil mode only apply on Vulkan.
     * OpenGL code sets those states itself.
     */
    public static void renderPortalArea(
        Portal portal, Vec3 fogColor,
        Matrix4f modelViewMatrix, Matrix4f projectionMatrix,
        boolean doFaceCulling, boolean doModifyColor,
        boolean doModifyDepth, boolean doClip,
        RenderTarget target, boolean depthAlways, IPVulkanStencil.StencilMode stencilMode
    ) {
        MeshData mesh = buildViewAreaMesh(fogColor, portal, CHelper.getCurrentCameraPos());
        if (mesh == null) {
            return;
        }
        
        boolean vulkan = IPBackend.isVulkan();
        
        // An occluded portal is only probed, so the draw must not change the color, the depth or the stencil.
        boolean probe = vulkan && IPVulkanOcclusion.isProbing();
        boolean writeColor = !probe && doModifyColor && !(portal.isFuseView() && IPGlobal.maxPortalLayer != 0);
        boolean writeDepth = !probe && doModifyDepth && !portal.isFuseView();
        
        boolean shouldReverseCull = PortalRendering.isRenderingOddNumberOfMirrors();
        if (shouldReverseCull) {
            MyRenderHelper.applyMirrorFaceCulling();
        }
        
        if (doClip) {
            if (PortalRendering.isRendering()) {
                FrontClipping.setupInnerClipping(
                    PortalRendering.getActiveClippingPlane(),
                    modelViewMatrix, 0  // don't do adjustment
                );
            }
        }
        else {
            FrontClipping.disableClipping();
        }
        
        CHelper.enableDepthClamp();
        
        try {
            PortalDraw.drawMesh(
                "portal area",
                PortalPipelines.portalArea(
                    doFaceCulling, writeColor, writeDepth,
                    vulkan && depthAlways && !probe,
                    vulkan && !probe ? stencilMode : IPVulkanStencil.StencilMode.NONE
                ),
                mesh, target,
                modelViewMatrix, IPRenderSystem.uploadProjectionMatrix(projectionMatrix),
                null, doClip, false
            );
        }
        finally {
            CHelper.disableDepthClamp();
            
            if (shouldReverseCull) {
                MyRenderHelper.recoverFaceCulling();
            }
            
            if (PortalRendering.isRendering()) {
                FrontClipping.disableClipping();
            }
        }
        
        CHelper.checkGlError();
    }
    
    /**
     * Builds the triangles of the portal view area relative to the camera.
     * Returns null when the portal shape has no triangles.
     */
    @Nullable
    public static MeshData buildViewAreaMesh(Vec3 fogColor, Portal portal, Vec3 cameraPos) {
        IPTesselator tessellator = IPTesselator.getInstance();
        BufferBuilder bufferBuilder = tessellator
            .begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        
        Vec3 originRelativeToCamera = portal.getOriginPos().subtract(cameraPos);
        
        // The area shaders dither the view by this alpha.
        float opacity = portal.getViewOpacity(cameraPos);
        
        TriangleConsumer vertexOutput = (p0x, p0y, p0z, p1x, p1y, p1z, p2x, p2y, p2z) -> {
            bufferBuilder
                .addVertex((float) p0x, (float) p0y, (float) p0z)
                .setColor((float) fogColor.x, (float) fogColor.y, (float) fogColor.z, opacity);
            bufferBuilder
                .addVertex((float) p1x, (float) p1y, (float) p1z)
                .setColor((float) fogColor.x, (float) fogColor.y, (float) fogColor.z, opacity);
            bufferBuilder
                .addVertex((float) p2x, (float) p2y, (float) p2z)
                .setColor((float) fogColor.x, (float) fogColor.y, (float) fogColor.z, opacity);
        };
        
        portal.renderViewAreaMesh(originRelativeToCamera, vertexOutput);
        
        return bufferBuilder.build();
    }
    
    public static void outputTriangle(
        TriangleConsumer vertexOutput, Vec3 center,
        Vec3 localXAxis, Vec3 localYAxis,
        double p0x, double p0y, double p1x, double p1y, double p2x, double p2y
    ) {
        vertexOutput.accept(
            center.x + p0x * localXAxis.x() + p0y * localYAxis.x(),
            center.y + p0x * localXAxis.y() + p0y * localYAxis.y(),
            center.z + p0x * localXAxis.z() + p0y * localYAxis.z(),
            center.x + p1x * localXAxis.x() + p1y * localYAxis.x(),
            center.y + p1x * localXAxis.y() + p1y * localYAxis.y(),
            center.z + p1x * localXAxis.z() + p1y * localYAxis.z(),
            center.x + p2x * localXAxis.x() + p2y * localYAxis.x(),
            center.y + p2x * localXAxis.y() + p2y * localYAxis.y(),
            center.z + p2x * localXAxis.z() + p2y * localYAxis.z()
        );
    }
    
    @Deprecated
    private static void generateTriangleForNormalShape(
        TriangleConsumer vertexOutput,
        Portal portal,
        Vec3 posInPlayerCoordinate
    ) {
        //avoid floating point error for converted global portal
        final double w = Math.min(portal.getWidth(), 23333);
        final double h = Math.min(portal.getHeight(), 23333);
        
        Vec3 localXAxis = portal.getAxisW().scale(w / 2);
        Vec3 localYAxis = portal.getAxisH().scale(h / 2);
        
        outputFullQuad(vertexOutput, posInPlayerCoordinate, localXAxis, localYAxis);
        
    }
    
    @Deprecated
    private static void generateTriangleForGlobalPortal(
        TriangleConsumer vertexOutput,
        Portal portal,
        Vec3 portalOriginLocal
    ) {
        Vec3 cameraPosFromPortalOrigin = portalOriginLocal.scale(-1);
        
        Vec3 cameraPosFromPortalOriginProjected =
            portal.getLocalVecProjectedToPlane(cameraPosFromPortalOrigin);
        
        Vec3 localCenter = portalOriginLocal.add(cameraPosFromPortalOriginProjected);
        
        double r = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 - 16;
        if (TransformationManager.isIsometricView) {
            r *= 2;
        }
        
        double distance = Math.abs(cameraPosFromPortalOrigin.dot(portal.getNormal()));
        if (distance > 200) {
            r = r * 200 / distance;
        }
        
        Vec3 localXAxis = portal.getAxisW().scale(r);
        Vec3 localYAxis = portal.getAxisH().scale(r);
        
        outputFullQuad(vertexOutput, localCenter, localXAxis, localYAxis);
    }
    
    public static void outputFullQuad(
        TriangleConsumer vertexOutput, Vec3 posInPlayerCoordinate,
        Vec3 localXAxis, Vec3 localYAxis
    ) {
        outputTriangle(
            vertexOutput, posInPlayerCoordinate,
            localXAxis, localYAxis, 1, 1, -1, 1, 1, -1
        );
        outputTriangle(
            vertexOutput, posInPlayerCoordinate,
            localXAxis, localYAxis, -1, 1, -1, -1, 1, -1
        );
    }
}
