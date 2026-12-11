package qouteall.imm_ptl.core.compat.distanthorizons_compatibility;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiBlazeTextureWrapper;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import org.jetbrains.annotations.Nullable;
import qouteall.q_misc_util.Helper;

/**
 * Backs up and restores the color and depth textures that the Blaze3D backend of Distant Horizons draws LODs into.
 * Distant Horizons reads them again when it fades the vanilla chunks,
 * so a portal view that renders LODs in between would otherwise leave its own LODs in them.
 * This is the Vulkan counterpart of {@link IPDistantHorizonsBlazeBackup}.
 * <p>
 * The copies go through the command encoder, so they must run outside of a render pass.
 * The Vulkan backend keeps every texture in the general layout and adds a barrier after each copy.
 */
public class IPDistantHorizonsVulkanBackup {
    
    private static final int BACKUP_USAGE = GpuTexture.USAGE_COPY_DST
        | GpuTexture.USAGE_COPY_SRC
        | GpuTexture.USAGE_TEXTURE_BINDING
        | GpuTexture.USAGE_RENDER_ATTACHMENT;
    
    @Nullable
    private GpuTexture colorBackup;
    @Nullable
    private GpuTexture depthBackup;
    private int backupWidth = 0;
    private int backupHeight = 0;
    
    // The Distant Horizons textures found by the last resolve call.
    @Nullable
    private GpuTexture dhColor;
    @Nullable
    private GpuTexture dhDepth;
    
    private boolean loggedFirstSave = false;
    private boolean loggedFirstRestore = false;
    
    /**
     * True when the last save copied something.
     */
    public boolean hasContent = false;
    
    public void save() {
        hasContent = false;
        
        if (!resolveDhTextures()) {
            return;
        }
        
        ensureBackupTextures();
        
        copy(dhColor, colorBackup);
        copy(dhDepth, depthBackup);
        hasContent = true;
        
        if (!loggedFirstSave) {
            loggedFirstSave = true;
            Helper.LOGGER.debug("Distant Horizons Vulkan fade input saved ({}x{})", backupWidth, backupHeight);
        }
    }
    
    public void restore() {
        if (!hasContent || colorBackup == null || depthBackup == null) {
            return;
        }
        
        if (!resolveDhTextures()) {
            return;
        }
        
        if (dhColor.getWidth(0) != backupWidth || dhColor.getHeight(0) != backupHeight
            || !dhColor.getFormat().equals(colorBackup.getFormat())
            || !dhDepth.getFormat().equals(depthBackup.getFormat())
        ) {
            // The textures were recreated in between, so the copy would not line up.
            return;
        }
        
        copy(colorBackup, dhColor);
        copy(depthBackup, dhDepth);
        
        if (!loggedFirstRestore) {
            loggedFirstRestore = true;
            Helper.LOGGER.debug("Distant Horizons Vulkan fade input restored ({}x{})", backupWidth, backupHeight);
        }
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
        
        dhColor = getTexture(color.payload);
        dhDepth = getTexture(depth.payload);
        if (dhColor == null || dhDepth == null || dhColor.isClosed() || dhDepth.isClosed()) {
            return false;
        }
        
        return dhColor.getWidth(0) > 0 && dhColor.getHeight(0) > 0
            && dhDepth.getWidth(0) == dhColor.getWidth(0) && dhDepth.getHeight(0) == dhColor.getHeight(0);
    }
    
    /**
     * The wrapped object of a Distant Horizons Blaze texture is an array that holds the texture first.
     */
    @Nullable
    private static GpuTexture getTexture(IDhApiBlazeTextureWrapper wrapper) {
        if (wrapper.getWrappedMcObject() instanceof Object[] parts
            && parts.length > 0
            && parts[0] instanceof GpuTexture texture
        ) {
            return texture;
        }
        return null;
    }
    
    private void ensureBackupTextures() {
        int width = dhColor.getWidth(0);
        int height = dhColor.getHeight(0);
        
        if (colorBackup != null && depthBackup != null
            && backupWidth == width && backupHeight == height
            && colorBackup.getFormat().equals(dhColor.getFormat())
            && depthBackup.getFormat().equals(dhDepth.getFormat())
        ) {
            return;
        }
        
        if (colorBackup != null) {
            colorBackup.close();
        }
        if (depthBackup != null) {
            depthBackup.close();
        }
        
        var device = RenderSystem.getDevice();
        colorBackup = device.createTexture(
            "IP DH color backup", BACKUP_USAGE, dhColor.getFormat(), width, height, 1, 1
        );
        depthBackup = device.createTexture(
            "IP DH depth backup", BACKUP_USAGE, dhDepth.getFormat(), width, height, 1, 1
        );
        backupWidth = width;
        backupHeight = height;
        
        Helper.LOGGER.info(
            "Distant Horizons Vulkan backup allocated: color {}, depth {}, size {}x{}",
            dhColor.getFormat(), dhDepth.getFormat(), width, height
        );
    }
    
    private void copy(GpuTexture source, GpuTexture destination) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
            source, destination, 0, 0, 0, 0, 0, backupWidth, backupHeight
        );
    }
}
