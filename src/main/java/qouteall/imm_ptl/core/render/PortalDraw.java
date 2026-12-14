package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;

/**
 * Draws a mesh with a custom pipeline in its own render pass.
 */
public class PortalDraw {
    private static boolean depthAlways = false;
    
    /**
     * Makes the next framebuffer unbind be skipped.
     * It is set while a draw pass is ending, because the caller rebinds a framebuffer right afterwards.
     */
    public static boolean suppressUnbind = false;
    
    /**
     * Called by the command encoder mixin after the pipeline state of a draw has been applied.
     * Pipelines have no depth function that always passes, so it is forced here.
     */
    public static void afterSetup() {
        if (depthAlways) {
            IPGlHelper.gsm()._depthFunc(GL11.GL_ALWAYS);
        }
    }
    
    public static void drawMesh(
        String label, RenderPipeline pipeline, MeshData meshData, RenderTarget target,
        Matrix4f modelView, @Nullable GpuBufferSlice projection,
        @Nullable Consumer<RenderPass> setup, boolean clip, boolean depthAlways
    ) {
        drawMesh(
            label, pipeline, meshData, target, modelView, projection,
            setup, clip, depthAlways, new Vector4f(1, 1, 1, 1)
        );
    }
    
    /**
     * Draws the mesh into the target.
     * The mesh is closed afterwards.
     * The target stays bound after the render pass for the raw GL code that follows.
     * The stencil state, depth range and cull face mode are not part of a pipeline, so they stay as the raw GL code set them.
     *
     * @param projection  the projection uniform, or null to use the currently bound one
     * @param setup       binds extra uniforms and samplers, and may change the viewport, before the draw
     * @param clip        whether the portal clipping plane is applied to this draw
     * @param depthAlways whether the depth test always passes while the depth write still follows the pipeline,
     *                    which is ignored on Vulkan
     * @param colorModulator the color that the fragment color is multiplied by
     */
    public static void drawMesh(
        String label, RenderPipeline pipeline, MeshData meshData, RenderTarget target,
        Matrix4f modelView, @Nullable GpuBufferSlice projection,
        @Nullable Consumer<RenderPass> setup, boolean clip, boolean depthAlways,
        Vector4f colorModulator
    ) {
        GpuTextureView color = target.getColorTextureView();
        GpuTextureView depth = target.hasDepth() ? target.getDepthTextureView() : null;
        
        drawMeshToViews(
            label, pipeline, meshData, color, depth,
            modelView, projection, setup, clip, depthAlways,
            () -> IPGlHelper.bindWrite(target, false),
            colorModulator
        );
    }
    
    public static void drawMeshToViews(
        String label, RenderPipeline pipeline, MeshData meshData,
        GpuTextureView color, @Nullable GpuTextureView depth,
        Matrix4f modelView, @Nullable GpuBufferSlice projection,
        @Nullable Consumer<RenderPass> setup, boolean clip, boolean depthAlways,
        Runnable restoreFramebuffer
    ) {
        drawMeshToViews(
            label, pipeline, meshData, color, depth, modelView, projection,
            setup, clip, depthAlways, restoreFramebuffer, new Vector4f(1, 1, 1, 1)
        );
    }
    
    /**
     * Draws the mesh into explicit attachments.
     * The framebuffer that the render pass binds is not the caller's one, so the caller supplies the code that rebinds it.
     */
    public static void drawMeshToViews(
        String label, RenderPipeline pipeline, MeshData meshData,
        GpuTextureView color, @Nullable GpuTextureView depth,
        Matrix4f modelView, @Nullable GpuBufferSlice projection,
        @Nullable Consumer<RenderPass> setup, boolean clip, boolean depthAlways,
        Runnable restoreFramebuffer, Vector4f colorModulator
    ) {
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(
            modelView, colorModulator, new Vector3f(), new Matrix4f()
        );
        
        boolean oldForce = FrontClipping.forceApplyClipping;
        FrontClipping.forceApplyClipping = clip;
        PortalDraw.depthAlways = depthAlways;
        
        GpuDevice device = RenderSystem.getDevice();
        GpuBuffer vertexBuffer = null;
        GpuBuffer ownedIndexBuffer = null;
        
        try (meshData) {
            vertexBuffer = device.createBuffer(
                () -> "Immersive Portals vertices " + label, GpuBuffer.USAGE_VERTEX, meshData.vertexBuffer()
            );
            
            GpuBuffer indexBuffer;
            IndexType indexType;
            if (meshData.indexBuffer() == null) {
                RenderSystem.AutoStorageIndexBuffer sequential =
                    RenderSystem.getSequentialBuffer(meshData.drawState().primitiveTopology());
                indexBuffer = sequential.getBuffer(meshData.drawState().indexCount());
                indexType = sequential.type();
            }
            else {
                ownedIndexBuffer = device.createBuffer(
                    () -> "Immersive Portals indices " + label, GpuBuffer.USAGE_INDEX, meshData.indexBuffer()
                );
                indexBuffer = ownedIndexBuffer;
                indexType = meshData.drawState().indexType();
            }
            
            try (RenderPass pass = device.createCommandEncoder().createRenderPass(
                () -> "Immersive Portals " + label,
                depth != null ? RenderPassLayouts.COLOR_DEPTH : RenderPassLayouts.COLOR_ONLY,
                color, Optional.empty(), depth, OptionalDouble.empty()
            )) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transform);
                if (projection != null) {
                    pass.setUniform("Projection", projection);
                }
                if (setup != null) {
                    setup.accept(pass);
                }
                pass.setVertexBuffer(0, vertexBuffer.slice());
                pass.setIndexBuffer(indexBuffer, indexType);
                pass.drawIndexed(meshData.drawState().indexCount(), 1, 0, 0, 0);
                suppressUnbind = true;
            }
        }
        finally {
            if (vertexBuffer != null) {
                vertexBuffer.close();
            }
            if (ownedIndexBuffer != null) {
                ownedIndexBuffer.close();
            }
            if (depthAlways && !IPBackend.isVulkan()) {
                IPGlHelper.gsm()._depthFunc(GL11.GL_GEQUAL);
            }
            suppressUnbind = false;
            PortalDraw.depthAlways = false;
            FrontClipping.forceApplyClipping = oldForce;
            restoreFramebuffer.run();
        }
    }
}
