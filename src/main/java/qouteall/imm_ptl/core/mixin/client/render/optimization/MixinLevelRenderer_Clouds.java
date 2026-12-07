package qouteall.imm_ptl.core.mixin.client.render.optimization;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.render.IPCloudMeshPool;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/**
 * Builds each cloud mesh once and shares it between all views that need it, see {@link IPCloudMeshPool}.
 * The pool lookup runs before the vanilla rebuild check and marks the mesh as already built on a hit.
 * The cell computation must stay identical to the one in {@link CloudRenderer#prepare}.
 */
@Mixin(CloudRenderer.class)
public abstract class MixinLevelRenderer_Clouds {
    @Shadow
    private boolean needsRebuild;
    
    @Shadow
    private int prevCellX;
    
    @Shadow
    private int prevCellZ;
    
    @Shadow
    private CloudRenderer.RelativeCameraPos prevRelativeCameraPos;
    
    @Shadow
    @Nullable
    private CloudStatus prevCloudStatus;
    
    @Shadow
    @Nullable
    private CloudRenderer.TextureData texture;
    
    @Shadow
    private int quadCount;
    
    @Shadow
    @Nullable
    private MappableRingBuffer utb;
    
    @Unique
    private IPCloudMeshPool.@Nullable Key ip_pendingKey = null;
    
    @Inject(method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V", at = @At("HEAD"))
    private void ip_lookUpPool(
        int color, CloudStatus cloudStatus, float bottomY, int range,
        Vec3 cameraPosition, long gameTime, float partialTicks, CallbackInfo ci
    ) {
        ip_pendingKey = null;
        
        if (!IPGlobal.cloudOptimization) {
            ip_releasePool();
            return;
        }
        
        CloudRenderer.TextureData texture = this.texture;
        if (texture == null) {
            return;
        }
        
        if (this.utb != null && !IPCloudMeshPool.owns(this.utb)) {
            // A pool buffer that was removed from the pool is closed by the pool itself.
            if (!IPCloudMeshPool.isPoolBuffer(this.utb)) {
                this.utb.close();
            }
            this.utb = null;
        }
        
        int radiusCells = Mth.ceil(range * 16 / 12.0F);
        
        float relativeBottomY = (float) (bottomY - cameraPosition.y);
        float relativeTopY = relativeBottomY + 4.0F;
        CloudRenderer.RelativeCameraPos relativeCameraPos;
        if (relativeTopY < 0.0F) {
            relativeCameraPos = CloudRenderer.RelativeCameraPos.ABOVE_CLOUDS;
        }
        else if (relativeBottomY > 0.0F) {
            relativeCameraPos = CloudRenderer.RelativeCameraPos.BELOW_CLOUDS;
        }
        else {
            relativeCameraPos = CloudRenderer.RelativeCameraPos.INSIDE_CLOUDS;
        }
        
        float cloudOffset = (float) (gameTime % (texture.width() * 400L)) + partialTicks;
        double cloudX = cameraPosition.x + cloudOffset * 0.030000001F;
        double cloudZ = cameraPosition.z + 3.96F;
        double textureWidthBlocks = texture.width() * 12.0;
        double textureHeightBlocks = texture.height() * 12.0;
        cloudX -= Mth.floor(cloudX / textureWidthBlocks) * textureWidthBlocks;
        cloudZ -= Mth.floor(cloudZ / textureHeightBlocks) * textureHeightBlocks;
        int cellX = Mth.floor(cloudX / 12.0);
        int cellZ = Mth.floor(cloudZ / 12.0);
        
        IPCloudMeshPool.Key key = new IPCloudMeshPool.Key(
            texture, relativeCameraPos, cloudStatus, cellX, cellZ, radiusCells
        );
        
        IPCloudMeshPool.Entry entry = IPCloudMeshPool.get(key);
        
        if (entry != null) {
            this.utb = entry.utb();
            this.quadCount = entry.quadCount();
            this.needsRebuild = false;
            this.prevCellX = cellX;
            this.prevCellZ = cellZ;
            this.prevRelativeCameraPos = relativeCameraPos;
            this.prevCloudStatus = cloudStatus;
            return;
        }
        
        // Vanilla allocates a new buffer for this mesh, so the pooled buffers stay untouched.
        this.utb = null;
        this.needsRebuild = true;
        ip_pendingKey = key;
    }
    
    @Inject(method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V", at = @At("RETURN"))
    private void ip_storeBuiltMesh(CallbackInfo ci) {
        IPCloudMeshPool.Key key = ip_pendingKey;
        ip_pendingKey = null;
        
        if (key != null && this.utb != null) {
            IPCloudMeshPool.put(key, this.utb, this.quadCount);
        }
        
        if (IPGlobal.cloudOptimization) {
            IPCloudMeshPool.setViewMesh(WorldRenderInfo.getRenderingLayer(), this.utb, this.quadCount);
        }
    }
    
    // The renderer is shared by all views of a dimension, so a nested view's prepare replaces the outer view's mesh.
    // Each draw therefore switches back to the mesh that its own view prepared.
    @Inject(
        method = {
            "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            "renderOit(Lnet/minecraft/client/CloudStatus;Lnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/oit/OitRenderPassProvider$Parameters;)V",
            "render(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V"
        },
        at = @At("HEAD")
    )
    private void ip_restoreViewMesh(CallbackInfo ci) {
        if (!IPGlobal.cloudOptimization) {
            return;
        }
        
        IPCloudMeshPool.Entry entry = IPCloudMeshPool.getViewMesh(WorldRenderInfo.getRenderingLayer());
        
        if (entry != null) {
            this.utb = entry.utb();
            this.quadCount = entry.quadCount();
        }
    }
    
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_onEndFrame(CallbackInfo ci) {
        IPCloudMeshPool.onEndFrame();
    }
    
    @Inject(method = "markForRebuild", at = @At("HEAD"))
    private void ip_onMarkForRebuild(CallbackInfo ci) {
        ip_releasePool();
    }
    
    @Inject(method = "close", at = @At("HEAD"))
    private void ip_onClose(CallbackInfo ci) {
        ip_releasePool();
    }
    
    // Retires the meshes that were built from this renderer's texture and drops its reference to a retired one.
    @Unique
    private void ip_releasePool() {
        IPCloudMeshPool.clearTexture(this.texture);
        if (this.utb != null && IPCloudMeshPool.isPoolBuffer(this.utb)) {
            this.utb = null;
        }
    }
}
