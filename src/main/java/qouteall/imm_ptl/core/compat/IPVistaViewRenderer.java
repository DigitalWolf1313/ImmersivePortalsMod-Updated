package qouteall.imm_ptl.core.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.mehvahdjukaar.vista.api.VistaClientApi;
import net.mehvahdjukaar.vista.api.client.IExtraViewRenderer;
import net.mehvahdjukaar.vista.api.client.VistaPass;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisCompatibilityPortalRenderer;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisPortalRenderer;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.render.renderer.RendererUsingStencil;

public class IPVistaViewRenderer implements IExtraViewRenderer {
    
    private boolean renderingIrisFeed = false;
    
    static void register() {
        VistaClientApi.registerExtraViewRenderer(new IPVistaViewRenderer());
    }
    
    // Vista then skips its main view occlusion tests and does not cache the sky and fog colors.
    @Override
    public boolean isRenderingExtraView() {
        return WorldRenderInfo.isRendering();
    }
    
    // Vista renders a pass only when the client world is the world of the pass owner.
    @Override
    public void wrapPassRenderer(VistaPass pass, Runnable passRenderer) {
        // Enabling stencil recreates the buffers, so this must happen before Vista binds the canvas.
        if (IPCGlobal.renderer == IPCGlobal.rendererUsingStencil) {
            RenderTarget canvas = pass.canvas();
            if (!IPPortingLibCompat.getIsStencilEnabled(canvas)) {
                IPPortingLibCompat.setIsStencilEnabled(canvas, true);
            }
        }
        
        Minecraft client = Minecraft.getInstance();
        Level source = pass.owner().getLevel();
        ClientLevel oldWorld = client.level;
        if (!(source instanceof ClientLevel world) || oldWorld == null || world == oldWorld) {
            passRenderer.run();
            return;
        }
        
        LevelRenderer oldRenderer = client.levelRenderer;
        LightTexture oldLight = client.gameRenderer.lightTexture();
        Level oldDispatcherWorld = client.getBlockEntityRenderDispatcher().level;
        try {
            client.level = world;
            ((IEMinecraftClient) client).ip_setWorldRenderer(ClientWorldLoader.getWorldRenderer(world.dimension()));
            ((IEGameRenderer) client.gameRenderer).ip_setLightmapTextureManager(
                ClientWorldLoader.getDimensionRenderHelper(world.dimension()).lightmapTexture);
            ((IEParticleManager) client.particleEngine).ip_setWorld(world);
            client.getBlockEntityRenderDispatcher().level = world;
            passRenderer.run();
        }
        finally {
            client.level = oldWorld;
            ((IEMinecraftClient) client).ip_setWorldRenderer(oldRenderer);
            ((IEGameRenderer) client.gameRenderer).ip_setLightmapTextureManager(oldLight);
            ((IEParticleManager) client.particleEngine).ip_setWorld(oldWorld);
            client.getBlockEntityRenderDispatcher().level = oldDispatcherWorld;
        }
    }
    
    @Override
    public void wrapLevelRenderer(VistaPass pass, Camera camera, Matrix4f view, Matrix4f projection,
        Runnable levelRenderer) {
        Camera oldCamera = RenderStates.originalCamera;
        Matrix4f oldProjection = RenderStates.basicProjectionMatrix;
        RenderStates.originalCamera = camera;
        RenderStates.basicProjectionMatrix = new Matrix4f(projection);
        
        boolean stencilWasEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        int stencilFunc = GL11.glGetInteger(GL11.GL_STENCIL_FUNC);
        int stencilRef = GL11.glGetInteger(GL11.GL_STENCIL_REF);
        int stencilMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
        int stencilFail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
        int stencilDepthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL);
        int stencilDepthPass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);
        
        PortalRenderer portalRenderer = IPCGlobal.renderer;
        PortalRenderer feedRenderer = getIrisFeedRenderer(portalRenderer);
        
        try {
            if (feedRenderer != null) {
                renderingIrisFeed = true;
                IPCGlobal.renderer = feedRenderer;
                feedRenderer.prepareRendering();
            }
            if (portalRenderer == IPCGlobal.rendererUsingStencil) {
                // Vista's clear does not include the stencil buffer.
                pass.canvas().bindWrite(false);
                GL11.glClearStencil(0);
                GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
                GL11.glEnable(GL11.GL_STENCIL_TEST);
                RendererUsingStencil.setStencilLimitation(0);
            }
            levelRenderer.run();
            if (feedRenderer != null) {
                feedRenderer.onBeforeHandRendering(view);
                feedRenderer.finishRendering();
            }
        }
        finally {
            if (feedRenderer != null) {
                IPCGlobal.renderer = portalRenderer;
                renderingIrisFeed = false;
            }
            GL11.glStencilFunc(stencilFunc, stencilRef, stencilMask);
            GL11.glStencilOp(stencilFail, stencilDepthFail, stencilDepthPass);
            if (stencilWasEnabled) {
                GL11.glEnable(GL11.GL_STENCIL_TEST);
            }
            else {
                GL11.glDisable(GL11.GL_STENCIL_TEST);
            }
            RenderStates.originalCamera = oldCamera;
            RenderStates.basicProjectionMatrix = oldProjection;
        }
    }
    
    // Returns the Iris renderer dedicated to feeds.
    // Returns null when the current renderer can render the feed.
    private PortalRenderer getIrisFeedRenderer(PortalRenderer portalRenderer) {
        if (renderingIrisFeed || PortalRendering.isRendering()) {
            return null;
        }
        if (portalRenderer == IrisPortalRenderer.instance) {
            return IrisPortalRenderer.vistaInstance;
        }
        if (portalRenderer == IrisCompatibilityPortalRenderer.instance) {
            return IrisCompatibilityPortalRenderer.vistaInstance;
        }
        if (portalRenderer == IrisCompatibilityPortalRenderer.debugModeInstance) {
            return IrisCompatibilityPortalRenderer.vistaDebugInstance;
        }
        return null;
    }
}
