
package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import qouteall.q_misc_util.Helper;

import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT;

public class IPIrisHelper {
    
    private static int blitReadFramebuffer = 0;
    private static int blitDrawFramebuffer = 0;
    private static boolean loggedBlitFallback = false;
    
    public static void copyDepthStencil(
        RenderTarget from, RenderTarget to,
        boolean copyDepth, boolean copyStencil
    ) {
        from.unbindWrite();
        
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
        
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        
        GL30.glBlitFramebuffer(
            0, 0, from.width, from.height,
            0, 0, to.width, to.height,
            mask, GL_NEAREST
        );
        
        from.unbindWrite();
    }
    
    /**
     * Returns whether glCopyImageSubData can be called.
     * It needs OpenGL 4.3 or ARB_copy_image, which macOS does not provide.
     */
    public static boolean isCopyImageSubDataSupported() {
        return GL.getCapabilities().glCopyImageSubData != 0;
    }
    
    public static void newCopyDepthStencil(
        RenderTarget from, RenderTarget to
    ) {
        if (!isCopyImageSubDataSupported()) {
            blitRenderTarget(from, to, GL_DEPTH_BUFFER_BIT);
            return;
        }
        
        GL43C.glCopyImageSubData(
            from.getDepthTextureId(),
            GL43C.GL_TEXTURE_2D,
            0,
            0,
            0,
            0,
            to.getDepthTextureId(),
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
    
    public static void copyColor(
        RenderTarget from, RenderTarget to
    ) {
        if (!isCopyImageSubDataSupported()) {
            blitRenderTarget(from, to, GL_COLOR_BUFFER_BIT);
            return;
        }
        
        GL43C.glCopyImageSubData(
            from.getColorTextureId(),
            GL43C.GL_TEXTURE_2D,
            0,
            0,
            0,
            0,
            to.getColorTextureId(),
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
    
    /** Copies level 0 of one 2D texture into another texture with a compatible format. */
    public static void copyTexture2D(int from, int to, int width, int height) {
        GL43C.glCopyImageSubData(
            from, GL43C.GL_TEXTURE_2D, 0, 0, 0, 0,
            to, GL43C.GL_TEXTURE_2D, 0, 0, 0, 0,
            width, height, 1
        );
    }
    
    /**
     * Copies level 0 of one 2D texture into another texture with the same format.
     * It uses a framebuffer blit when glCopyImageSubData is unavailable.
     * The blit path only works for color formats that can be framebuffer attachments, and for depth-only formats.
     */
    public static void copyTexture2D(int from, int to, int width, int height, boolean depth) {
        if (isCopyImageSubDataSupported()) {
            copyTexture2D(from, to, width, height);
            return;
        }
        
        logBlitFallback();
        
        if (blitReadFramebuffer == 0) {
            blitReadFramebuffer = GL30C.glGenFramebuffers();
            blitDrawFramebuffer = GL30C.glGenFramebuffers();
        }
        
        int attachment = depth ? GL30C.GL_DEPTH_ATTACHMENT : GL30C.GL_COLOR_ATTACHMENT0;
        int buffer = depth ? GL11C.GL_NONE : GL30C.GL_COLOR_ATTACHMENT0;
        int mask = depth ? GL_DEPTH_BUFFER_BIT : GL_COLOR_BUFFER_BIT;
        
        int oldRead = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
        boolean srgb = GL11C.glIsEnabled(GL30C.GL_FRAMEBUFFER_SRGB);
        
        try {
            if (scissor) {
                GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
            }
            if (srgb) {
                GL11C.glDisable(GL30C.GL_FRAMEBUFFER_SRGB);
            }
            
            // A depth-only framebuffer is incomplete unless its color draw and read buffers are none.
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, blitReadFramebuffer);
            GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, attachment, GL11C.GL_TEXTURE_2D, from, 0);
            GL11C.glReadBuffer(buffer);
            
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, blitDrawFramebuffer);
            GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, attachment, GL11C.GL_TEXTURE_2D, to, 0);
            GL11C.glDrawBuffer(buffer);
            
            GL30C.glBlitFramebuffer(
                0, 0, width, height,
                0, 0, width, height,
                mask, GL_NEAREST
            );
            
            GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, attachment, GL11C.GL_TEXTURE_2D, 0, 0);
            GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, attachment, GL11C.GL_TEXTURE_2D, 0, 0);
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
    
    private static void blitRenderTarget(RenderTarget from, RenderTarget to, int mask) {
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
            
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
            GL30C.glBlitFramebuffer(
                0, 0, width, height,
                0, 0, width, height,
                mask, GL_NEAREST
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
