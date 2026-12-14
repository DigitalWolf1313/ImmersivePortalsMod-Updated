package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.Uniform;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import qouteall.imm_ptl.core.render.IPTesselator;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.my_util.SignalBiArged;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.Raster;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.lwjgl.opengl.GL11.GL_BACK;
import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_FRONT;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.glCullFace;
import static org.lwjgl.opengl.GL11.glReadPixels;

@SuppressWarnings("resource")
public class MyRenderHelper {
    
    public static final Minecraft client = Minecraft.getInstance();
    
    
//    public static final SignalBiArged<ResourceProvider, Consumer<ShaderInstance>> loadShaderSignal =
//        new SignalBiArged<>();
    
    public static void init() {
        
//        loadShaderSignal.connect((resourceManager, resultConsumer) -> {
//            try {
//                DrawFbInAreaShader shader = new DrawFbInAreaShader(
//                    getResourceFactory(resourceManager),
//                    "portal_draw_fb_in_area",
//                    DefaultVertexFormat.POSITION_COLOR
//                );
//                resultConsumer.accept(shader);
//                drawFbInAreaShader = shader;
//            }
//            catch (IOException e) {
//                throw new RuntimeException(e);
//            }
//        });
        
//        loadShaderSignal.connect((resourceManager, resultConsumer) -> {
//            try {
//                ShaderInstance shader = new ShaderInstance(
//                    getResourceFactory(resourceManager),
//                    "portal_area",
//                    DefaultVertexFormat.POSITION_COLOR
//                );
//                resultConsumer.accept(shader);
//                portalAreaShader = shader;
//            }
//            catch (IOException e) {
//                throw new RuntimeException(e);
//            }
//        });
//
//        loadShaderSignal.connect((resourceManager, resultConsumer) -> {
//            try {
//                ShaderInstance shader = new ShaderInstance(
//                    getResourceFactory(resourceManager),
//                    "blit_screen_noblend",
//                    DefaultVertexFormat.POSITION_TEX_COLOR
//                );
//                resultConsumer.accept(shader);
//                blitScreenNoBlendShader = shader;
//            }
//            catch (IOException e) {
//                throw new RuntimeException(e);
//            }
//        });
    }
    
//    // vanilla hardcodes the shader namespace to be "minecraft"
//    private static ResourceProvider getResourceFactory(ResourceProvider resourceManager) {
//        ResourceProvider resourceFactory = new ResourceProvider() {
//            @Override
//            public Optional<Resource> getResource(Identifier resourceLocation) {
//                Identifier corrected = McHelper.newResourceLocation(
//                    "immersive_portals", resourceLocation.getPath());
//                return resourceManager.getResource(corrected);
//            }
//        };
//        return resourceFactory;
//    }
    
//    public static class DrawFbInAreaShader extends ShaderInstance {
//
//        public final Uniform uniformW;
//        public final Uniform uniformH;
//
//        public DrawFbInAreaShader(
//            ResourceProvider factory, String name, VertexFormat format
//        ) throws IOException {
//            super(factory, name, format);
//
//            uniformW = getUniform("w");
//            uniformH = getUniform("h");
//        }
//
//        void loadWidthHeight(int w, int h) {
//            uniformW.set((float) w);
//            uniformH.set((float) h);
//        }
//    }
//
//    public static DrawFbInAreaShader drawFbInAreaShader;
//    public static ShaderInstance portalAreaShader;
//    public static ShaderInstance blitScreenNoBlendShader;
//
    /**
     * Draws the framebuffer's color into the screen region covered by the portal view area.
     * The framebuffer must have the same size as the main render target.
     * Both faces are drawn, as the visibility of the portal has already been decided by an earlier test.
     */
    public static void drawPortalAreaWithFramebuffer(
        Portal portal,
        RenderTarget textureProvider,
        Matrix4f modelViewMatrix,
        Matrix4f projectionMatrix
    ) {
        drawPortalAreaWithFramebuffer(
            portal, textureProvider, client.gameRenderer.mainRenderTarget(),
            modelViewMatrix, projectionMatrix
        );
    }
    
    /**
     * Draws the framebuffer's color into the region of the destination covered by the portal view area.
     * The framebuffer and the destination must have the same size.
     */
    public static void drawPortalAreaWithFramebuffer(
        Portal portal,
        RenderTarget textureProvider,
        RenderTarget destination,
        Matrix4f modelViewMatrix,
        Matrix4f projectionMatrix
    ) {
        MeshData mesh = ViewAreaRenderer.buildViewAreaMesh(Vec3.ZERO, portal, CHelper.getCurrentCameraPos());
        if (mesh == null) {
            return;
        }
        
        PortalDraw.drawMesh(
            "framebuffer in portal area",
            PortalPipelines.drawFbInArea(false),
            mesh, destination,
            modelViewMatrix, IPRenderSystem.uploadProjectionMatrix(projectionMatrix),
            pass -> pass.setUniform(
                "DiffuseSampler", textureProvider.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
            ),
            false, false
        );
    }
    
    // The color goes through the color modulator instead of vertex bytes,
    // so that it matches the float fog color that terrain fades into.
    public static void renderScreenTriangle(Vec3 color) {
        renderScreenTriangle(
            true, false, false, 255, 255, 255, 255,
            new Vector4f((float) color.x, (float) color.y, (float) color.z, 1.0f)
        );
    }
    
    public static void renderScreenTriangle(boolean writeColor, boolean writeDepth, boolean depthTest) {
        renderScreenTriangle(writeColor, writeDepth, depthTest, 255, 255, 255, 255);
    }
    
    /**
     * Fills the whole main render target with a white triangle that applies a Vulkan stencil operation.
     */
    public static void renderScreenTriangle(
        boolean writeColor, boolean writeDepth, boolean depthTest, IPVulkanStencil.StencilMode stencilMode
    ) {
        renderScreenTriangle(
            client.gameRenderer.mainRenderTarget(), writeColor, writeDepth, depthTest, stencilMode
        );
    }
    
    /**
     * Fills the whole target with a white triangle that applies a Vulkan stencil operation.
     */
    public static void renderScreenTriangle(
        RenderTarget target, boolean writeColor, boolean writeDepth, boolean depthTest,
        IPVulkanStencil.StencilMode stencilMode
    ) {
        PortalDraw.drawMesh(
            "screen triangle",
            PortalPipelines.screenTriangle(writeColor, writeDepth, depthTest, stencilMode),
            buildScreenTriangleMesh(255, 255, 255, 255), target,
            new Matrix4f(), IPRenderSystem.uploadProjectionMatrix(new Matrix4f()),
            null, false, false
        );
    }
    
    /**
     * Fills the whole main render target with a triangle in clip space.
     * The depth range, the stencil state and the cull face mode come from the raw GL state.
     */
    public static void renderScreenTriangle(
        boolean writeColor, boolean writeDepth, boolean depthTest,
        int r, int g, int b, int a
    ) {
        renderScreenTriangle(
            writeColor, writeDepth, depthTest, r, g, b, a, new Vector4f(1, 1, 1, 1)
        );
    }
    
    // The modulator multiplies the vertex colors in the fragment shader.
    public static void renderScreenTriangle(
        boolean writeColor, boolean writeDepth, boolean depthTest,
        int r, int g, int b, int a, Vector4f colorModulator
    ) {
        PortalDraw.drawMesh(
            "screen triangle",
            PortalPipelines.screenTriangle(writeColor, writeDepth, depthTest),
            buildScreenTriangleMesh(r, g, b, a), client.gameRenderer.mainRenderTarget(),
            new Matrix4f(), IPRenderSystem.uploadProjectionMatrix(new Matrix4f()),
            null, false, false, colorModulator
        );
    }
    
    private static MeshData buildScreenTriangleMesh(int r, int g, int b, int a) {
        IPTesselator tessellator = IPTesselator.getInstance();
        BufferBuilder bufferBuilder = tessellator
            .begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        
        bufferBuilder.addVertex(1, -1, 0).setColor(r, g, b, a);
        bufferBuilder.addVertex(1, 1, 0).setColor(r, g, b, a);
        bufferBuilder.addVertex(-1, 1, 0).setColor(r, g, b, a);
        
        bufferBuilder.addVertex(-1, 1, 0).setColor(r, g, b, a);
        bufferBuilder.addVertex(-1, -1, 0).setColor(r, g, b, a);
        bufferBuilder.addVertex(1, -1, 0).setColor(r, g, b, a);
        
        return bufferBuilder.buildOrThrow();
    }
    
    /**
     * {@link RenderTarget#blitToScreen(int, int)}
     */
    public static void drawScreenFrameBuffer(
        RenderTarget textureProvider,
        boolean doUseAlphaBlend,
        boolean doEnableModifyAlpha
    ) {
        int x = 0;
        int y = 0;
        
        int viewportWidth = textureProvider.width;
        int viewportHeight = textureProvider.height;
        
        drawFramebufferWithCoordinatesAndDimensions(
            textureProvider, doUseAlphaBlend, doEnableModifyAlpha,
            x, y, viewportWidth, viewportHeight
        );
    }

    public static void drawFramebuffer(
            RenderTarget textureProvider, boolean doUseAlphaBlend, boolean doEnableModifyAlpha,
            float xMin, float xMax, float yMin, float yMax
    ) {
        drawFramebufferWithCoordinatesAndDimensions(
                textureProvider,
                doUseAlphaBlend, doEnableModifyAlpha,
                0, 0,
                client.getWindow().getWidth(),
                client.getWindow().getHeight()
        );
    }

    public static void drawFramebufferWithViewport(
            RenderTarget textureProvider, boolean doUseAlphaBlend, boolean doEnableModifyAlpha,
            float left, float right, float bottom, float up,
            int viewportWidth, int viewportHeight
    ) {
        drawFramebufferWithCoordinatesAndDimensions(
                textureProvider,
                doUseAlphaBlend, doEnableModifyAlpha,
                0, 0,
                viewportWidth, viewportHeight
        );
    }
    
    public static void drawFramebufferWithBounds(
        RenderTarget textureProvider, boolean doUseAlphaBlend, boolean doEnableModifyAlpha,
        int xMin, int xMax, int yMin, int yMax
    ) {

        drawFramebufferWithCoordinatesAndDimensions(
            textureProvider,
            doUseAlphaBlend, doEnableModifyAlpha,
            xMin, yMin,
            Mth.abs(xMax - xMin),
            Mth.abs(yMax - yMin)
        );
    }
    
    /**
     * {@link RenderTarget#blitToScreen(int, int)}
     */
    @SuppressWarnings("resource")
    @IPVanillaCopy
    public static void drawFramebufferWithCoordinatesAndDimensions(
        RenderTarget textureProvider, boolean doUseAlphaBlend, boolean doEnableModifyAlpha,
        int x, int y, int viewportWidth, int viewportHeight
    ) {
        drawFramebufferWithCoordinatesAndDimensions(
            textureProvider, client.gameRenderer.mainRenderTarget(), doUseAlphaBlend, doEnableModifyAlpha,
            x, y, viewportWidth, viewportHeight
        );
    }
    
    /**
     * Draws the whole source framebuffer into the destination framebuffer.
     * The raw GL stencil state is applied to the destination's stencil attachment.
     */
    public static void drawScreenFrameBufferTo(
        RenderTarget source, RenderTarget destination,
        boolean doUseAlphaBlend, boolean doEnableModifyAlpha
    ) {
        drawFramebufferWithCoordinatesAndDimensions(
            source, destination, doUseAlphaBlend, doEnableModifyAlpha,
            0, 0, source.width, source.height
        );
    }
    
    @SuppressWarnings("resource")
    @IPVanillaCopy
    public static void drawFramebufferWithCoordinatesAndDimensions(
        RenderTarget textureProvider, RenderTarget destination,
        boolean doUseAlphaBlend, boolean doEnableModifyAlpha,
        int x, int y, int viewportWidth, int viewportHeight
    ) {
        CHelper.checkGlError();
        
        BufferBuilder bufferBuilder = IPTesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
        bufferBuilder.addVertex(0.0f, 0.0f, 0.0f);
        bufferBuilder.addVertex(1.0f, 0.0f, 0.0f);
        bufferBuilder.addVertex(1.0f, 1.0f, 0.0f);
        bufferBuilder.addVertex(0.0f, 1.0f, 0.0f);
        
        int viewportY = textureProvider.height - viewportHeight - y;
        
        // When alpha blending is on, the framebuffer is treated as premultiplied.
        // The framebuffer should be initialized with zero color and zero alpha.
        // Then the result equals rendering the translucent content directly onto the target:
        // color = fbColor * 1 + dstColor * (1 - contentAlpha)
        PortalDraw.drawMesh(
            "blit framebuffer",
            PortalPipelines.blit(doUseAlphaBlend, doEnableModifyAlpha),
            bufferBuilder.buildOrThrow(), destination,
            new Matrix4f(), null,
            pass -> {
                pass.setUniform(
                    "InSampler", textureProvider.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
                );
                // Vulkan passes cannot change the viewport, so only blits of the whole target are correct there.
                if (!IPBackend.isVulkan()) {
                    GlStateManager._viewport(x, viewportY, viewportWidth, viewportHeight);
                }
            },
            false, false
        );
        
        if (!IPBackend.isVulkan()) {
            GlStateManager._depthMask(true);
            GlStateManager._colorMask(ColorTargetState.WRITE_ALL);
            
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        }
        
        CHelper.checkGlError();
    }
    
    /**
     * Copies the depth of the source into the destination with a draw.
     * Unlike a blit, a draw works between different depth formats, such as float depth and float depth-stencil.
     * Unlike a texture copy, it keeps the hardware depth metadata of the destination valid.
     * Both targets must have the same size. The raw GL stencil test is turned off.
     */
    public static void copyDepth(RenderTarget source, RenderTarget destination) {
        CHelper.checkGlError();
        
        BufferBuilder bufferBuilder = IPTesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
        bufferBuilder.addVertex(0.0f, 0.0f, 0.0f);
        bufferBuilder.addVertex(1.0f, 0.0f, 0.0f);
        bufferBuilder.addVertex(1.0f, 1.0f, 0.0f);
        bufferBuilder.addVertex(0.0f, 1.0f, 0.0f);
        
        if (!IPBackend.isVulkan()) {
            GL11.glDisable(GL11.GL_STENCIL_TEST);
        }
        
        PortalDraw.drawMesh(
            "copy depth",
            PortalPipelines.copyDepth(),
            bufferBuilder.buildOrThrow(), destination,
            new Matrix4f(), null,
            pass -> {
                pass.setUniform(
                    "InSampler", source.getDepthTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
                );
                if (!IPBackend.isVulkan()) {
                    GlStateManager._viewport(0, 0, destination.width, destination.height);
                }
            },
            false, false
        );
        
        if (!IPBackend.isVulkan()) {
            GlStateManager._depthMask(true);
            GlStateManager._colorMask(ColorTargetState.WRITE_ALL);
            
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        }
        
        CHelper.checkGlError();
    }
    
    // it will remove the light sections that are marked to be removed
    // if not, light data will cause minor memory leak
    // and wrongly remove the light data when the chunks get reloaded to client
    // this should not run before world rendering or the smooth lighting may become abnormal in section edge
    public static void lateUpdateLight() {
        if (!ClientWorldLoader.getIsInitialized()) {
            return;
        }
        
        // Vanilla only runs the light updates of the player's level before the frame.
        // A level that a portal view renders must also apply its queued light data every frame.
        // Otherwise the sections compiled for that view have no light until the view stops rendering.
        ClientWorldLoader.getClientWorlds().forEach(world -> {
            if (world != client.level) {
                world.getChunkSource().getLightEngine().runLightUpdates();
            }
        });
    }
    
    /**
     * If we don't do this
     * the future created in {@link SectionRenderDispatcher#uploadSectionLayer}
     * may never complete
     */
    public static void earlyRemoteUpload() {
        if (!ClientWorldLoader.getIsInitialized()) {
            return;
        }
        
        ClientWorldLoader.WORLD_RENDERER_MAP.forEach((dim, worldRenderer) -> {
            Validate.notNull(client.level, "client.level is null");
            if (client.level.dimension() != dim) {
                SectionRenderDispatcher dispatcher = worldRenderer.sectionRenderDispatcher();
                if (dispatcher != null) {
                    // Chunk compile threads add staged allocations under this lock.
                    dispatcher.lock();
                    try {
                        dispatcher.uploadTerrainBuffersToGpu();
                    }
                    finally {
                        dispatcher.unlock();
                    }
                }
            }
        });
    }
    
    public static void applyMirrorFaceCulling() {
        // On Vulkan the front face is dynamic state that is set when a pipeline is bound.
        if (IPBackend.isVulkan()) {
            IPVulkanFrontFace.setMirrored(true);
        }
        else {
            glCullFace(GL_FRONT);
        }
    }
    
    public static void recoverFaceCulling() {
        if (IPBackend.isVulkan()) {
            IPVulkanFrontFace.setMirrored(false);
        }
        else {
            glCullFace(GL_BACK);
        }
    }
    
    public static void clearAlphaTo1(RenderTarget mcFrameBuffer) {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        IPGlHelper.bindWrite(mcFrameBuffer, true);
        GlStateManager._colorMask(ColorTargetState.WRITE_ALPHA);
        GL11.glClearColor(0, 0, 0, 1.0f);
        GlStateManager._clear(GL_COLOR_BUFFER_BIT);
        GlStateManager._colorMask(ColorTargetState.WRITE_ALL);
    }
    
    public static void restoreViewPort() {
        // Vulkan takes the viewport from the render area of each pass.
        if (IPBackend.isVulkan()) {
            return;
        }
        
        Minecraft client = Minecraft.getInstance();
        GlStateManager._viewport(
            0,
            0,
            client.gameRenderer.mainRenderTarget().width,
            client.gameRenderer.mainRenderTarget().height
        );
    }
    
    public static float transformFogDistance(float value) {
        if (!WorldRenderInfo.isFogEnabled()) {
            return value * 23333;
        }
        
        // just disable fog for fuse-view portals for now
        if (PortalRendering.isRendering()) {
            Portal renderingPortal = PortalRendering.getRenderingPortal();
            
            if (renderingPortal.isFuseView()) {
                return value * 23333;
            }
        }
        
        // as non-fuse-view portals does not apply scale transformation to modelview,
        // there is no need to transform fog distance (both with and without sodium)
        
        return value;
    }
    
    private static boolean debugEnabled = false;
    
    @SuppressWarnings("OptionalGetWithoutIsPresent")
    public static void debugFramebufferDepth() {
        if (!debugEnabled) {
            return;
        }
        debugEnabled = false;
        
        int width = client.gameRenderer.mainRenderTarget().width;
        int height = client.gameRenderer.mainRenderTarget().height;
        
        
        ByteBuffer directBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN);
        
        FloatBuffer floatBuffer = directBuffer.asFloatBuffer();
        
        glReadPixels(
            0, 0, width, height,
            GL_DEPTH_COMPONENT, GL_FLOAT, floatBuffer
        );
        
        float[] data = new float[width * height];
        
        floatBuffer.rewind();
        floatBuffer.get(data);
        
        float maxValue = (float) IntStream.range(0, data.length)
            .mapToDouble(i -> data[i]).max().getAsDouble();
        float minValue = (float) IntStream.range(0, data.length)
            .mapToDouble(i -> data[i]).min().getAsDouble();
        
        byte[] grayData = new byte[width * height];
        for (int i = 0; i < data.length; i++) {
            float datum = data[i];
            
            datum = (datum - minValue) / (maxValue - minValue);
            
            grayData[i] = (byte) (datum * 255);
        }
        
        BufferedImage bufferedImage =
            new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        
        bufferedImage.setData(
            Raster.createRaster(
                bufferedImage.getSampleModel(),
                new DataBufferByte(grayData, grayData.length), new Point()
            )
        );
        
        System.out.println("oops");
    }
    
    public static void debugFramebufferColorRed() {
        if (!debugEnabled) {
            return;
        }
        debugEnabled = false;
        
        int width = client.gameRenderer.mainRenderTarget().width;
        int height = client.gameRenderer.mainRenderTarget().height;
        
        
        ByteBuffer directBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN);
        
        FloatBuffer floatBuffer = directBuffer.asFloatBuffer();
        
        glReadPixels(
            0, 0, width, height,
            GL_RED, GL_FLOAT, floatBuffer
        );
        
        float[] data = new float[width * height];
        
        floatBuffer.rewind();
        floatBuffer.get(data);
        
        float maxValue = (float) IntStream.range(0, data.length)
            .mapToDouble(i -> data[i]).max().getAsDouble();
        float minValue = (float) IntStream.range(0, data.length)
            .mapToDouble(i -> data[i]).min().getAsDouble();
        
        byte[] grayData = new byte[width * height];
        for (int i = 0; i < data.length; i++) {
            float datum = data[i];
            
            datum = (datum - minValue) / (maxValue - minValue);
            
            grayData[i] = (byte) (datum * 255);
        }
        
        BufferedImage bufferedImage =
            new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        
        bufferedImage.setData(
            Raster.createRaster(
                bufferedImage.getSampleModel(),
                new DataBufferByte(grayData, grayData.length), new Point()
            )
        );
        
        System.out.println("oops");
    }
}
