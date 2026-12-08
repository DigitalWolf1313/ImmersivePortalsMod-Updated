package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import qouteall.imm_ptl.core.render.IPBackend;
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
        
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, IPGlHelper.getFbo(from));
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, IPGlHelper.getFbo(to));
        
        GL30.glBlitFramebuffer(
            0, 0, from.width, from.height,
            0, 0, to.width, to.height,
            mask, GL_NEAREST
        );
        
        IPGlHelper.unbindWrite();
    }
    
    private static int lastLoggedFromFormat = -1;
    private static int lastLoggedToFormat = -1;
    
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
        if (IPBackend.isVulkan()) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                from.getColorTexture(), to.getColorTexture(), 0, 0, 0, 0, 0,
                Math.min(from.width, to.width), Math.min(from.height, to.height)
            );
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
    
}
