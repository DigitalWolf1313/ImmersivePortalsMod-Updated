package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.IPGlHelper;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.StencilTargetHelper;
import qouteall.q_misc_util.Helper;

import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT;

public class IPIrisHelper {
    
    private static boolean loggedBlitFallback = false;
    
    public static void copyDepthStencil(
        RenderTarget from, RenderTarget to,
        boolean copyDepth, boolean copyStencil
    ) {
        if (IPBackend.isVulkan()) {
            copyDepthOnVulkan(from, to);
            return;
        }
        
        IPGlHelper.unbindWrite();
        
        int mask = 0;
        
        if (copyDepth) {
            if (copyStencil) {
                mask = GL_DEPTH_BUFFER_BIT | GL_STENCIL_BUFFER_BIT;
            }
            else {
                mask = GL_DEPTH_BUFFER_BIT;
            }
        }
        else {
            if (copyStencil) {
                mask = GL_STENCIL_BUFFER_BIT;
            }
            else {
                throw new RuntimeException();
            }
        }
        
        IPGlHelper.gsm()._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, IPGlHelper.getFbo(from));
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, IPGlHelper.getFbo(to));
        
        GL30.glBlitFramebuffer(
            0, 0, from.width, from.height,
            0, 0, to.width, to.height,
            mask, GL_NEAREST
        );
        
        IPGlHelper.unbindWrite();
    }
    
    /**
     * Copies the depth of one target into another whose depth format may differ.
     * A blit needs identical formats, so a mismatch is copied with a draw instead.
     */
    public static void copyDepthAcrossFormats(RenderTarget from, RenderTarget to) {
        if (IPBackend.isVulkan()) {
            copyDepthOnVulkan(from, to);
            return;
        }
        
        int fromFormat = StencilTargetHelper.getInternalFormat(IPGlHelper.getDepthTextureId(from));
        int toFormat = StencilTargetHelper.getInternalFormat(IPGlHelper.getDepthTextureId(to));
        boolean sameFormat = fromFormat == toFormat;
        
        if (sameFormat) {
            copyDepthStencil(from, to, true, false);
        }
        else {
            MyRenderHelper.copyDepth(from, to);
        }
    }
    
    /**
     * Copies the depth of one target into another.
     * A texture copy needs identical formats and also copies the stencil aspect when there is one.
     * A draw is used when the formats differ.
     */
    private static void copyDepthOnVulkan(RenderTarget from, RenderTarget to) {
        GpuTexture source = from.getDepthTexture();
        GpuTexture destination = to.getDepthTexture();
        if (source.getFormat() == destination.getFormat()) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                source, destination, 0, 0, 0, 0, 0,
                Math.min(from.width, to.width), Math.min(from.height, to.height)
            );
        }
        else {
            MyRenderHelper.copyDepth(from, to);
        }
    }
    
    public static void copyColor(
        RenderTarget from, RenderTarget to
    ) {
        if (IPBackend.isVulkan()) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                from.getColorTexture(), to.getColorTexture(), 0, 0, 0, 0, 0,
                Math.min(from.width, to.width), Math.min(from.height, to.height)
            );
            return;
        }
        
        if (!isCopyImageSubDataSupported()) {
            blitColor(from, to);
            return;
        }
        
        GL43C.glCopyImageSubData(
            IPGlHelper.getColorTextureId(from),
            GL43C.GL_TEXTURE_2D,
            0,
            0,
            0,
            0,
            IPGlHelper.getColorTextureId(to),
            GL43C.GL_TEXTURE_2D,
            0,
            0,
            0,
            0,
            from.width,
            from.height,
            1
        );
    }
    
    
    /**
     * Returns whether glCopyImageSubData can be called.
     * It needs OpenGL 4.3 or ARB_copy_image, which macOS does not provide.
     */
    public static boolean isCopyImageSubDataSupported() {
        return GL.getCapabilities().glCopyImageSubData != 0;
    }
    
    /**
     * Copies the color of one target into another with a framebuffer blit.
     * It restores the framebuffer bindings, the scissor test and the sRGB state afterwards.
     */
    private static void blitColor(RenderTarget from, RenderTarget to) {
        logBlitFallback();
        
        int oldRead = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
        boolean srgb = GL11C.glIsEnabled(GL30C.GL_FRAMEBUFFER_SRGB);
        
        int width = Math.min(from.width, to.width);
        int height = Math.min(from.height, to.height);
        
        try {
            if (scissor) {
                GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
            }
            if (srgb) {
                GL11C.glDisable(GL30C.GL_FRAMEBUFFER_SRGB);
            }
            
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, IPGlHelper.getFbo(from));
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, IPGlHelper.getFbo(to));
            GL30C.glBlitFramebuffer(
                0, 0, width, height,
                0, 0, width, height,
                GL_COLOR_BUFFER_BIT, GL_NEAREST
            );
        }
        finally {
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, oldRead);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, oldDraw);
            if (scissor) {
                GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
            }
            if (srgb) {
                GL11C.glEnable(GL30C.GL_FRAMEBUFFER_SRGB);
            }
        }
    }
    
    private static void logBlitFallback() {
        if (!loggedBlitFallback) {
            loggedBlitFallback = true;
            Helper.LOGGER.info(
                "[iPortal] glCopyImageSubData is unavailable, using framebuffer blits for Iris compatibility copies."
            );
        }
    }
    
}
