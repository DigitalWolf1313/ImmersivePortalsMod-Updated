package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import qouteall.imm_ptl.core.render.IPGlHelper;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.StencilTargetHelper;
import qouteall.q_misc_util.Helper;

import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT;

public class IPIrisHelper {
    
    public static void copyDepthStencil(
        RenderTarget from, RenderTarget to,
        boolean copyDepth, boolean copyStencil
    ) {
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
        
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, IPGlHelper.getFbo(from));
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, IPGlHelper.getFbo(to));
        
        GL30.glBlitFramebuffer(
            0, 0, from.width, from.height,
            0, 0, to.width, to.height,
            mask, GL_NEAREST
        );
        
        IPGlHelper.unbindWrite();
    }
    
    public static boolean isCopyImageSubDataSupported() {
        return GL.getCapabilities().glCopyImageSubData != 0;
    }
    
    private static int lastLoggedFromFormat = -1;
    private static int lastLoggedToFormat = -1;
    
    /**
     * Copies the depth of one target into another whose depth format may differ.
     * A blit needs identical formats, so a mismatch is copied with a draw instead.
     */
    public static void copyDepthAcrossFormats(RenderTarget from, RenderTarget to) {
        int fromFormat = StencilTargetHelper.getInternalFormat(IPGlHelper.getDepthTextureId(from));
        int toFormat = StencilTargetHelper.getInternalFormat(IPGlHelper.getDepthTextureId(to));
        boolean sameFormat = fromFormat == toFormat;
        
        // Temporary debug log. It prints only when the format pair changes.
        if (fromFormat != lastLoggedFromFormat || toFormat != lastLoggedToFormat) {
            lastLoggedFromFormat = fromFormat;
            lastLoggedToFormat = toFormat;
            Helper.LOGGER.info(
                "[IP-Iris] Depth copy from 0x{} to 0x{} uses {}",
                Integer.toHexString(fromFormat), Integer.toHexString(toFormat),
                sameFormat ? "blit" : "draw"
            );
        }
        
        if (sameFormat) {
            copyDepthStencil(from, to, true, false);
        }
        else {
            MyRenderHelper.copyDepth(from, to);
        }
    }
    
    public static void newCopyDepthStencil(
        RenderTarget from, RenderTarget to
    ) {
        GL43C.glCopyImageSubData(
            IPGlHelper.getDepthTextureId(from),
            GL43C.GL_TEXTURE_2D,
            0,
            0,
            0,
            0,
            IPGlHelper.getDepthTextureId(to),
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
    
    /** Copies level 0 of one 2D texture into another texture with a compatible format. */
    public static void copyTexture2D(int from, int to, int width, int height) {
        GL43C.glCopyImageSubData(
            from, GL43C.GL_TEXTURE_2D, 0, 0, 0, 0,
            to, GL43C.GL_TEXTURE_2D, 0, 0, 0, 0,
            width, height, 1
        );
    }
    
}
