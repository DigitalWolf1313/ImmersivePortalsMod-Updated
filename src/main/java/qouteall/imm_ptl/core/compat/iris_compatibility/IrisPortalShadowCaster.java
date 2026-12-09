package qouteall.imm_ptl.core.compat.iris_compatibility;

import qouteall.imm_ptl.core.render.IPGlHelper;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import qouteall.imm_ptl.core.render.IPTesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CameraUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.IPRenderSystem;
import qouteall.imm_ptl.core.render.PortalDraw;
import qouteall.imm_ptl.core.render.PortalPipelines;
import qouteall.q_misc_util.Helper;

import java.util.ArrayList;
import java.util.List;

// Adds portal surfaces to the Iris shadow map as opaque geometry.
public class IrisPortalShadowCaster {
    // The render pass needs a color attachment, but the portal surfaces only matter for the shadow depth.
    // This texture takes the color output so the shadow color buffers stay untouched.
    private static GpuTexture dummyColorTexture;
    private static int dummyColorResolution = 0;
    
    private static boolean disabledByError = false;
    private static boolean loggedVulkanPath = false;
    
    // The pack's shadow program samples a texture, so a white one is bound to keep every fragment opaque.
    private static TextureResources whiteTexture;
    private static RenderPipeline shadowPipeline;
    
    public static void render() {
        if (!IPGlobal.irisPortalShadow || disabledByError) {
            return;
        }
        
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        Frustum frustum = ShadowRenderer.FRUSTUM;
        Matrix4f shadowModelView = ShadowRenderer.MODELVIEW;
        Matrix4f shadowProjection = ShadowRenderer.PROJECTION;
        
        if (level == null || frustum == null || shadowModelView == null || shadowProjection == null) {
            return;
        }
        
        if (!(IrisInterface.invoker.getCurrentPipeline() instanceof IEIrisNewWorldRenderingPipeline pipeline)) {
            return;
        }
        ShadowRenderTargets targets = pipeline.ip_getShadowRenderTargets();
        if (targets == null) {
            return;
        }
        
        List<Portal> portals = collectPortals(level, frustum);
        if (portals.isEmpty()) {
            return;
        }
        
        Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();
        Vec3 cameraVec = new Vec3(cameraPos.x, cameraPos.y, cameraPos.z);
        
        BufferBuilder builder = IPTesselator.getInstance()
            .begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        
        Vector3f transformed = new Vector3f();
        
        for (Portal portal : portals) {
            portal.renderViewAreaMesh(
                portal.getOriginPos().subtract(cameraVec),
                (x0, y0, z0, x1, y1, z1, x2, y2, z2) -> {
                    emitVertex(builder, shadowModelView, transformed, x0, y0, z0);
                    emitVertex(builder, shadowModelView, transformed, x1, y1, z1);
                    emitVertex(builder, shadowModelView, transformed, x2, y2, z2);
                }
            );
        }
        
        MeshData mesh = builder.build();
        if (mesh == null) {
            return;
        }
        
        // The render pass binds its own framebuffer, so the Iris shadow framebuffer is rebound afterwards.
        boolean vulkan = IPBackend.isVulkan();
        int previousFramebuffer = vulkan ? 0 : GL11C.glGetInteger(GL30C.GL_FRAMEBUFFER_BINDING);
        
        GpuDevice device = RenderSystem.getDevice();
        GpuTextureView colorView = null;
        GpuTextureView depthView = null;
        
        try {
            GpuTextureView drawColor;
            GpuTextureView drawDepth;
            
            if (vulkan) {
                // Iris only redirects a render pass to the shadow framebuffer when it targets the main render target.
                // Iris then substitutes the shadow framebuffer's attachments, which the pack's shadow program needs.
                RenderTarget main = client.gameRenderer.mainRenderTarget();
                drawColor = main.getColorTextureView();
                drawDepth = main.getDepthTextureView();
                
                if (!loggedVulkanPath) {
                    loggedVulkanPath = true;
                    Helper.LOGGER.info("[iPortal] Portal shadow casting uses the main render target on Vulkan");
                }
            }
            else {
                colorView = device.createTextureView(getDummyColorTexture(device, targets.getResolution()));
                depthView = device.createTextureView(targets.getDepthTexture());
                drawColor = colorView;
                drawDepth = depthView;
            }
            
            // The texture upload is a command, so it must happen before the render pass opens.
            TextureResources white = getWhiteTexture();
            
            // Keep portal surfaces that cross the orthographic near or far plane.
            CHelper.enableDepthClamp();
            
            // Vertices are already in shadow view space.
            PortalDraw.drawMeshToViews(
                "iris shadow", getShadowPipeline(),
                mesh, drawColor, drawDepth,
                new Matrix4f(), IPRenderSystem.uploadProjectionMatrix(shadowProjection),
                pass -> pass.setUniform(
                    "Sampler0", white.textureView(), white.sampler()
                ),
                false, false,
                () -> {
                    if (!vulkan) {
                        IPGlHelper.gsm()._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, previousFramebuffer);
                    }
                }
            );
        }
        catch (RuntimeException e) {
            disabledByError = true;
            Helper.LOGGER.error("[iPortal] Portal shadow casting failed and is disabled", e);
        }
        finally {
            CHelper.disableDepthClamp();
            if (colorView != null) {
                colorView.close();
            }
            if (depthView != null) {
                depthView.close();
            }
        }
        
        // Iris expects culling to remain disabled for the rest of the shadow pass.
        if (!vulkan) {
            IPGlHelper.gsm()._disableCull();
        }
    }
    
    // Iris replaces a pipeline with the shader pack's shadow program only for pipelines registered with it.
    // The pack's program applies the shadow distortion, so the portal surfaces line up with the rest of the shadow map.
    private static RenderPipeline getShadowPipeline() {
        if (shadowPipeline == null) {
            shadowPipeline = PortalPipelines.portalShadowArea();
            IrisPipelines.assignPipelineShadow(shadowPipeline, ShaderKey.SHADOW_BASIC_COLOR);
        }
        return shadowPipeline;
    }
    
    private static TextureResources getWhiteTexture() {
        if (whiteTexture == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixel(0, 0, -1);
            whiteTexture = TextureResources.from2dImage(() -> "ip_iris_shadow_white", image);
        }
        return whiteTexture;
    }
    
    private static GpuTexture getDummyColorTexture(GpuDevice device, int resolution) {
        if (dummyColorTexture == null || dummyColorResolution != resolution) {
            if (dummyColorTexture != null) {
                dummyColorTexture.close();
            }
            dummyColorTexture = device.createTexture(
                "ip_iris_shadow_dummy_color", GpuTexture.USAGE_RENDER_ATTACHMENT,
                GpuFormat.RGBA8_UNORM, resolution, resolution, 1, 1
            );
            dummyColorResolution = resolution;
        }
        return dummyColorTexture;
    }
    
    private static List<Portal> collectPortals(ClientLevel level, Frustum frustum) {
        List<Portal> portals = new ArrayList<>();
        
        // Global portals are excluded because they are not entities.
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof Portal portal)) {
                continue;
            }
            
            if (!portal.isPortalValid() || !portal.isVisible() || portal.isFuseView()
                || !portal.getRenderIrisShadow()) {
                continue;
            }
            
            if (!frustum.isVisible(portal.getThinBoundingBox())) {
                continue;
            }
            
            portals.add(portal);
        }
        
        return portals;
    }
    
    private static void emitVertex(
        BufferBuilder builder, Matrix4f modelView, Vector3f temp,
        double x, double y, double z
    ) {
        modelView.transformPosition((float) x, (float) y, (float) z, temp);
        builder.addVertex(temp.x, temp.y, temp.z).setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
