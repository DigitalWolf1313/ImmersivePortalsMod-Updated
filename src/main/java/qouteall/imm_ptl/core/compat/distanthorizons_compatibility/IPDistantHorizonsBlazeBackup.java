package qouteall.imm_ptl.core.compat.distanthorizons_compatibility;

import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.seibel.distanthorizons.common.render.blaze.BlazeDhMetaRenderer;
import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeTextureWrapper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Backs up and restores the color and depth textures that the Blaze3D backend of Distant Horizons draws LODs into.
 * Distant Horizons reads them again when it fades the vanilla chunks,
 * so a portal view that renders LODs in between would otherwise leave its own LODs in them.
 * Only loaded when the Blaze3D backend is active.
 */
public class IPDistantHorizonsBlazeBackup {
    
    private static final BlazeTextureWrapper backupColor = BlazeTextureWrapper.createColor("ip_dh_fade_backup_color");
    private static final BlazeTextureWrapper backupDepth = BlazeTextureWrapper.createDepth("ip_dh_fade_backup_depth");
    
    private static int readFramebuffer = -1;
    private static int drawFramebuffer = -1;
    
    /**
     * True when the last save copied something.
     */
    public static boolean hasContent = false;
    
    /**
     * Must be called with the raw GL framebuffer bindings preserved by the caller.
     */
    public static void save() {
        hasContent = false;
        
        BlazeDhMetaRenderer dh = BlazeDhMetaRenderer.INSTANCE;
        if (dh.dhColorTextureWrapper.isEmpty() || dh.dhDepthTextureWrapper.isEmpty()) {
            return;
        }
        
        backupColor.tryCreateOrResize(dh.dhColorTextureWrapper.getWidth(), dh.dhColorTextureWrapper.getHeight());
        backupDepth.tryCreateOrResize(dh.dhDepthTextureWrapper.getWidth(), dh.dhDepthTextureWrapper.getHeight());
        
        copy(dh.dhColorTextureWrapper, dh.dhDepthTextureWrapper, backupColor, backupDepth);
        hasContent = true;
    }
    
    /**
     * Must be called with the raw GL framebuffer bindings preserved by the caller.
     */
    public static void restore() {
        if (!hasContent) {
            return;
        }
        
        BlazeDhMetaRenderer dh = BlazeDhMetaRenderer.INSTANCE;
        if (dh.dhColorTextureWrapper.isEmpty() || dh.dhDepthTextureWrapper.isEmpty()) {
            return;
        }
        
        copy(backupColor, backupDepth, dh.dhColorTextureWrapper, dh.dhDepthTextureWrapper);
    }
    
    private static void copy(
        BlazeTextureWrapper srcColor, BlazeTextureWrapper srcDepth,
        BlazeTextureWrapper dstColor, BlazeTextureWrapper dstDepth
    ) {
        int width = srcColor.getWidth();
        int height = srcColor.getHeight();
        if (dstColor.getWidth() != width || dstColor.getHeight() != height
            || srcDepth.getWidth() != width || srcDepth.getHeight() != height
            || dstDepth.getWidth() != width || dstDepth.getHeight() != height
        ) {
            // The textures were resized in between, so the copy would not line up.
            return;
        }
        
        if (readFramebuffer == -1) {
            readFramebuffer = GL30.glGenFramebuffers();
            drawFramebuffer = GL30.glGenFramebuffers();
        }
        
        attach(readFramebuffer, srcColor, srcDepth);
        attach(drawFramebuffer, dstColor, dstDepth);
        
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
    
    private static void attach(int framebuffer, BlazeTextureWrapper color, BlazeTextureWrapper depth) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, glId(color), 0
        );
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, glId(depth), 0
        );
    }
    
    private static int glId(BlazeTextureWrapper wrapper) {
        return ((GlTexture) wrapper.getTexture()).glId();
    }
}
