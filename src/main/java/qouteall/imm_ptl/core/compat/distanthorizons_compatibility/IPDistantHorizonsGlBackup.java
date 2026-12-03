package qouteall.imm_ptl.core.compat.distanthorizons_compatibility;

import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Backs up and restores the framebuffer that the OpenGL backend of Distant Horizons draws LODs into.
 * Distant Horizons reads it again when it fades the vanilla chunks,
 * so a portal view that renders LODs in between would otherwise leave its own LODs in it.
 * Only loaded when the OpenGL backend is active.
 */
public class IPDistantHorizonsGlBackup {
    
    private static int backupFramebuffer = -1;
    private static int colorRenderbuffer = -1;
    private static int depthRenderbuffer = -1;
    private static int backupWidth = 0;
    private static int backupHeight = 0;
    
    /**
     * True when the last save copied something.
     */
    public static boolean hasContent = false;
    
    /**
     * Must be called with the raw GL framebuffer and renderbuffer bindings preserved by the caller.
     */
    public static void save(int width, int height) {
        hasContent = false;
    
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        if (dhFramebuffer <= 0) {
            return;
        }
    
        ensureBackupBuffers(width, height);
        blit(dhFramebuffer, backupFramebuffer, width, height);
        hasContent = true;
    }
    
    /**
     * Must be called with the raw GL framebuffer bindings preserved by the caller.
     */
    public static void restore() {
        if (!hasContent) {
            return;
        }
    
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        if (dhFramebuffer <= 0) {
            return;
        }
    
        blit(backupFramebuffer, dhFramebuffer, backupWidth, backupHeight);
    }
    
    private static void ensureBackupBuffers(int width, int height) {
        if (backupFramebuffer == -1) {
            backupFramebuffer = GL30.glGenFramebuffers();
            colorRenderbuffer = GL30.glGenRenderbuffers();
            depthRenderbuffer = GL30.glGenRenderbuffers();
            backupWidth = 0;
            backupHeight = 0;
        }
    
        if (backupWidth == width && backupHeight == height) {
            return;
        }
    
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, colorRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL11.GL_RGBA8, width, height);
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depthRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT32F, width, height);
    
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, backupFramebuffer);
        GL30.glFramebufferRenderbuffer(
            GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_RENDERBUFFER, colorRenderbuffer
        );
        GL30.glFramebufferRenderbuffer(
            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, depthRenderbuffer
        );
    
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Backup framebuffer is incomplete: " + status);
        }
    
        backupWidth = width;
        backupHeight = height;
    }
    
    private static void blit(int readFramebuffer, int drawFramebuffer, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    
        GL30.glBlitFramebuffer(
            0, 0, width, height,
            0, 0, width, height,
            GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT,
            GL11.GL_NEAREST
        );
    }
}
