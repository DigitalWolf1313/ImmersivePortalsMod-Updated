package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.backend.opengl.FrameBufferAttachment;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Objects;

/**
 * Bridges the pre-1.21.5 framebuffer-style calls to the GpuTexture-based render targets.
 * Vanilla binds a framebuffer only for the lifetime of a render pass and unbinds it afterwards,
 * so code that mixes raw GL calls with render targets must bind the framebuffer itself.
 * The bind and unbind methods do nothing on Vulkan, as render passes name their attachments.
 */
public class IPGlHelper {
    /**
     * Returns the OpenGL state manager of the device.
     * The device caches the GL state in it, so raw state changes must go through it.
     * Must not be called on Vulkan.
     */
    public static GlStateManager gsm() {
        return ((GlDevice) ((FrontendGpuDevice) RenderSystem.getDevice()).backend).stateManager();
    }
    
    /**
     * Returns the framebuffer object that has the target's color and depth textures attached.
     * It is the one that a vanilla render pass into the target binds, so binding it after such a pass is free.
     * The framebuffer comes from the device's framebuffer cache, which deletes it together with its attachments.
     */
    public static int getFbo(RenderTarget target) {
        GpuTextureView color = Objects.requireNonNull(target.getColorTextureView(), "no color texture");
        GlDevice device = (GlDevice) ((FrontendGpuDevice) RenderSystem.getDevice()).backend;
        GpuTextureView depth = target.getDepthTextureView();
        return device.frameBufferCache().getFbo(
            device.directStateAccess(),
            List.<FrameBufferAttachment>of((GlTextureView) color),
            depth == null ? null : (GlTextureView) depth
        );
    }
    
    public static int getColorTextureId(RenderTarget target) {
        return ((GlTexture) Objects.requireNonNull(target.getColorTexture(), "no color texture")).glId();
    }
    
    public static int glId(GpuTexture texture) {
        return ((GlTexture) Objects.requireNonNull(texture, "no texture")).glId();
    }
    
    public static int getDepthTextureId(RenderTarget target) {
        return ((GlTexture) Objects.requireNonNull(target.getDepthTexture(), "no depth texture")).glId();
    }
    
    /**
     * Binds the target for drawing with raw GL state.
     * The caller is responsible for unbinding when a later vanilla render pass is not going to rebind.
     */
    public static void bindWrite(RenderTarget target, boolean setViewport) {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        IPGlHelper.gsm()._glBindFramebuffer(GL30.GL_FRAMEBUFFER, getFbo(target));
        if (setViewport) {
            GL11.glViewport(0, 0, target.width, target.height);
        }
    }
    
    public static void unbindWrite() {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        IPGlHelper.gsm()._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }
    
    public static void bindRead(RenderTarget target) {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, getFbo(target));
    }
    
    public static void bindDraw(RenderTarget target) {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, getFbo(target));
    }
    
    /**
     * Clears the color and depth of the target with the given color.
     * Leaves the target bound as the write framebuffer on OpenGL.
     */
    public static void clear(RenderTarget target, float r, float g, float b, float a, boolean clearDepth) {
        if (IPBackend.isVulkan()) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            Vector4f color = new Vector4f(r, g, b, a);
            if (clearDepth && target.hasDepth()) {
                encoder.clearColorAndDepthTextures(
                    target.getColorTexture(), color,
                    target.getDepthTexture(), RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE
                );
            }
            else {
                encoder.clearColorTexture(target.getColorTexture(), color);
            }
            return;
        }
        
        bindWrite(target, true);
        IPGlHelper.gsm()._disableScissorTest();
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALL);
        GL11.glClearColor(r, g, b, a);
        int mask = GL11.GL_COLOR_BUFFER_BIT;
        if (clearDepth && target.hasDepth()) {
            IPGlHelper.gsm()._depthMask(true);
            GL11.glClearDepth(RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE);
            mask |= GL11.GL_DEPTH_BUFFER_BIT;
        }
        GlStateManager._clear(mask);
    }
    
    /**
     * Clears the framebuffer of a portal view to magenta and clears its depth.
     * The target must already be bound on OpenGL.
     */
    public static void clearPortalView(RenderTarget target) {
        if (IPBackend.isVulkan()) {
            clear(target, 1, 0, 1, 1, true);
            return;
        }
        
        GL11.glClearColor(1, 0, 1, 1);
        GL11.glClearDepth(1);
        GlStateManager._clear(
            GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
        );
        GL11.glDisable(GL11.GL_STENCIL_TEST);
    }
    
    /**
     * Clears only the alpha channel of the target's color attachment.
     * Vulkan has no clear that skips color channels, so it does nothing there.
     */
    public static void clearAlpha(RenderTarget target, float alpha) {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        bindWrite(target, true);
        IPGlHelper.gsm()._disableScissorTest();
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALPHA);
        GL11.glClearColor(0, 0, 0, alpha);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT);
        IPGlHelper.gsm()._colorMask(ColorTargetState.WRITE_ALL);
    }
}
