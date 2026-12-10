package qouteall.imm_ptl.core.compat.distanthorizons_compatibility;

import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiBlazeTextureWrapper;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import qouteall.q_misc_util.Helper;

/**
 * Backs up and restores the color and depth textures that the Blaze3D backend of Distant Horizons draws LODs into.
 * Distant Horizons reads them again when it fades the vanilla chunks,
 * so a portal view that renders LODs in between would otherwise leave its own LODs in them.
 * Only loaded when the Blaze3D backend is active.
 * <p>
 * The textures are found through the Distant Horizons API.
 * The backup lives in renderbuffers, so the copy itself needs no texture binding.
 */
public class IPDistantHorizonsBlazeBackup {
    
    private int dhFramebuffer = -1;
    private int backupFramebuffer = -1;
    private int colorRenderbuffer = -1;
    private int depthRenderbuffer = -1;
    private int backupWidth = 0;
    private int backupHeight = 0;
    private int backupColorFormat = 0;
    private int backupDepthFormat = 0;
    
    // The OpenGL names and size of the Distant Horizons textures found by the last resolve call.
    private int dhColorId;
    private int dhDepthId;
    private int dhWidth;
    private int dhHeight;
    private boolean loggedIncomplete = false;
    private boolean loggedBlitError = false;
    
    /**
     * True when the last save copied something.
     */
    public boolean hasContent = false;
    
    /**
     * Must be called with the raw GL framebuffer and renderbuffer bindings preserved by the caller.
     */
    public void save() {
        hasContent = false;
        
        if (!resolveDhTextures()) {
            return;
        }
        
        // A depth blit fails with GL_INVALID_OPERATION unless both depth formats are identical.
        ensureBackupBuffers(dhWidth, dhHeight, internalFormat(dhColorId), internalFormat(dhDepthId));
        
        if (!attachDhTextures()) {
            return;
        }
        blit(dhFramebuffer, backupFramebuffer, dhWidth, dhHeight);
        hasContent = true;
    }
    
    /**
     * Must be called with the raw GL framebuffer bindings preserved by the caller.
     */
    public void restore() {
        if (!hasContent) {
            return;
        }
        
        if (!resolveDhTextures()) {
            return;
        }
        if (dhWidth != backupWidth || dhHeight != backupHeight
            || internalFormat(dhColorId) != backupColorFormat
            || internalFormat(dhDepthId) != backupDepthFormat
        ) {
            // The textures were recreated in between, so the copy would not line up.
            return;
        }
        
        if (!attachDhTextures()) {
            return;
        }
        blit(backupFramebuffer, dhFramebuffer, backupWidth, backupHeight);
    }
    
    /**
     * Returns false when a Distant Horizons texture is missing or the textures differ in size.
     */
    private boolean resolveDhTextures() {
        IDhApiRenderProxy renderProxy = DhApi.Delayed.renderProxy;
        if (renderProxy == null) {
            return false;
        }
        
        DhApiResult<IDhApiBlazeTextureWrapper> color = renderProxy.getDhColorTextureBlazeWrapper();
        DhApiResult<IDhApiBlazeTextureWrapper> depth = renderProxy.getDhDepthTextureBlazeWrapper();
        if (!color.success || !depth.success || color.payload == null || depth.payload == null) {
            return false;
        }
        
        dhColorId = glId(color.payload);
        dhDepthId = glId(depth.payload);
        if (dhColorId <= 0 || dhDepthId <= 0) {
            return false;
        }
        
        dhWidth = color.payload.getWidth();
        dhHeight = color.payload.getHeight();
        return dhWidth > 0 && dhHeight > 0
            && depth.payload.getWidth() == dhWidth && depth.payload.getHeight() == dhHeight;
    }
    
    /**
     * Returns the OpenGL name of the texture, or -1 when the texture is not an OpenGL texture.
     * The wrapped object of a Distant Horizons Blaze texture is an array that holds the texture first.
     */
    private int glId(IDhApiBlazeTextureWrapper wrapper) {
        if (wrapper.getWrappedMcObject() instanceof Object[] parts
            && parts.length > 0
            && parts[0] instanceof GlTexture glTexture
        ) {
            return glTexture.glId();
        }
        return -1;
    }
    
    /**
     * Returns false when the framebuffer with the Distant Horizons textures is incomplete.
     */
    private boolean attachDhTextures() {
        if (dhFramebuffer == -1) {
            dhFramebuffer = GL30.glGenFramebuffers();
        }
        
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, dhFramebuffer);
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, dhColorId, 0
        );
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, dhDepthId, 0
        );
        
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            if (!loggedIncomplete) {
                loggedIncomplete = true;
                Helper.LOGGER.error(
                    "Distant Horizons Blaze textures cannot be attached: status 0x{}, color {}, depth {}, size {}x{}",
                    Integer.toHexString(status), dhColorId, dhDepthId, dhWidth, dhHeight
                );
            }
            return false;
        }
        return true;
    }
    
    /**
     * The previous texture is bound again, so the cached bindings of Blaze3D stay correct.
     */
    private int internalFormat(int textureId) {
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        int format = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
        return format;
    }
    
    private void ensureBackupBuffers(int width, int height, int colorFormat, int depthFormat) {
        if (backupFramebuffer == -1) {
            backupFramebuffer = GL30.glGenFramebuffers();
            colorRenderbuffer = GL30.glGenRenderbuffers();
            depthRenderbuffer = GL30.glGenRenderbuffers();
            backupWidth = 0;
            backupHeight = 0;
        }
        
        if (backupWidth == width && backupHeight == height
            && backupColorFormat == colorFormat && backupDepthFormat == depthFormat
        ) {
            return;
        }
        
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, colorRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, colorFormat, width, height);
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depthRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, depthFormat, width, height);
        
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
        backupColorFormat = colorFormat;
        backupDepthFormat = depthFormat;
        Helper.LOGGER.info(
            "Distant Horizons Blaze backup allocated: color format 0x{}, depth format 0x{}, size {}x{}",
            Integer.toHexString(colorFormat), Integer.toHexString(depthFormat), width, height
        );
    }
    
    private void blit(int readFramebuffer, int drawFramebuffer, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        
        int readStatus = GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER);
        int drawStatus = GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
        if (readStatus != GL30.GL_FRAMEBUFFER_COMPLETE || drawStatus != GL30.GL_FRAMEBUFFER_COMPLETE) {
            if (!loggedBlitError) {
                loggedBlitError = true;
                Helper.LOGGER.error(
                    "Distant Horizons Blaze backup blit framebuffers are incomplete: read {} status 0x{}, draw {} status 0x{}, size {}x{}",
                    readFramebuffer, Integer.toHexString(readStatus),
                    drawFramebuffer, Integer.toHexString(drawStatus),
                    width, height
                );
            }
            return;
        }
        
        GL30.glBlitFramebuffer(
            0, 0, width, height,
            0, 0, width, height,
            GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT,
            GL11.GL_NEAREST
        );
    }
}
