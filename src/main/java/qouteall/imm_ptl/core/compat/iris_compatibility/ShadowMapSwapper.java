package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.targets.RenderTarget;
import org.jetbrains.annotations.Nullable;
import qouteall.q_misc_util.Helper;

import java.util.ArrayDeque;

// Pool of shadow map backups (depth + color).
// The outer world's shadow map is copied into a Storage before a portal world overwrites it, and copied back afterwards.
public class ShadowMapSwapper {
    public static class Storage {
        private static final int USAGE = GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
        
        public final GpuTexture depthTexture;
        public final GpuTexture noTranslucents;
        private final int resolution;
        private final ShadowMapSwapper shadowMapSwapper;
        
        // The shadowcolor backups. An entry is null until it has been created.
        private final GpuTexture[] colorTextures;
        
        // Whether the shadowcolor buffer existed at the last copy.
        private final boolean[] colorBackedUp;
        
        public Storage(int resolution, ShadowMapSwapper shadowMapSwapper) {
            depthTexture = RenderSystem.getDevice().createTexture(
                "ip_shadowtex0_backup", USAGE, GpuFormat.D32_FLOAT, resolution, resolution, 1, 1
            );
            noTranslucents = RenderSystem.getDevice().createTexture(
                "ip_shadowtex1_backup", USAGE, GpuFormat.D32_FLOAT, resolution, resolution, 1, 1
            );
            this.resolution = resolution;
            this.shadowMapSwapper = shadowMapSwapper;
            
            int colorBufferNum = shadowMapSwapper.shadowRenderTargets.getRenderTargetCount();
            colorTextures = new GpuTexture[colorBufferNum];
            colorBackedUp = new boolean[colorBufferNum];
        }
        
        void dispose() {
            depthTexture.close();
            noTranslucents.close();
            
            for (int i = 0; i < colorTextures.length; i++) {
                if (colorTextures[i] != null) {
                    colorTextures[i].close();
                    colorTextures[i] = null;
                }
                colorBackedUp[i] = false;
            }
        }
        
        private GpuTexture createColorTexture(int index, GpuTexture like) {
            return RenderSystem.getDevice().createTexture(
                "ip_shadowcolor" + index + "_backup", USAGE, like.getFormat(), resolution, resolution, 1, 1
            );
        }
        
        private void copyTexture(GpuTexture source, GpuTexture destination) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                source, destination, 0, 0, 0, 0, 0, resolution, resolution
            );
        }
        
        private GpuTexture currentColorTexture(ShadowRenderTargets shadowRenderTargets, int index, RenderTarget target) {
            return target.getTextureView(shadowRenderTargets.isFlipped(index), false).texture();
        }
        
        void copyFromIrisShadowRenderTargets() {
            if (shadowMapSwapper.disposed) {
                return;
            }
            
            ShadowRenderTargets shadowRenderTargets = shadowMapSwapper.shadowRenderTargets;
            
            copyTexture(shadowRenderTargets.getDepthTexture(), depthTexture);
            copyTexture(shadowRenderTargets.getDepthTextureNoTranslucents(), noTranslucents);
            
            // Iris creates the shadowcolor buffers lazily, so some of them may not exist.
            for (int i = 0; i < colorTextures.length; i++) {
                RenderTarget target = shadowRenderTargets.get(i);
                colorBackedUp[i] = target != null;
                
                if (target == null) {
                    continue;
                }
                
                GpuTexture source = currentColorTexture(shadowRenderTargets, i, target);
                if (colorTextures[i] == null) {
                    colorTextures[i] = createColorTexture(i, source);
                }
                
                copyTexture(source, colorTextures[i]);
            }
        }
        
        void copyToIrisShadowRenderTargets() {
            if (shadowMapSwapper.disposed) {
                return;
            }
            
            ShadowRenderTargets shadowRenderTargets = shadowMapSwapper.shadowRenderTargets;
            
            copyTexture(depthTexture, shadowRenderTargets.getDepthTexture());
            copyTexture(noTranslucents, shadowRenderTargets.getDepthTextureNoTranslucents());
            
            for (int i = 0; i < colorTextures.length; i++) {
                RenderTarget target = shadowRenderTargets.get(i);
                if (colorBackedUp[i] && target != null) {
                    copyTexture(colorTextures[i], currentColorTexture(shadowRenderTargets, i, target));
                }
            }
        }
        
        public void restitute() {
            shadowMapSwapper.restituteStorage(this);
        }
    }
    
    private static final int storageNumLimit = 3;
    
    private final int shadowMapResolution;
    private final ShadowRenderTargets shadowRenderTargets;
    private int createdNum = 0;
    private final ArrayDeque<Storage> queue = new ArrayDeque<>();
    private boolean disposed = false;
    
    public ShadowMapSwapper(int resolution, ShadowRenderTargets shadowRenderTargets) {
        this.shadowMapResolution = resolution;
        this.shadowRenderTargets = shadowRenderTargets;
    }
    
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        
        if (queue.size() != createdNum) {
            // Storages that are still acquired are destroyed when they are restituted.
            Helper.LOGGER.warn(
                "[iPortal] Shadow Map Swapper disposed while {} of {} storages are still in use",
                createdNum - queue.size(), createdNum
            );
        }
        
        for (Storage storage : queue) {
            storage.dispose();
        }
        queue.clear();
    }
    
    @Nullable
    public Storage acquireStorage() {
        if (disposed) {
            return null;
        }
        
        if (queue.isEmpty()) {
            if (createdNum < storageNumLimit) {
                createdNum++;
                return new Storage(shadowMapResolution, this);
            }
            else {
                return null;
            }
        }
        return queue.pollFirst();
    }
    
    void restituteStorage(@Nullable Storage storage) {
        if (storage == null) {
            return;
        }
        
        if (disposed) {
            storage.dispose();
            return;
        }
        
        queue.addFirst(storage);
    }
}
