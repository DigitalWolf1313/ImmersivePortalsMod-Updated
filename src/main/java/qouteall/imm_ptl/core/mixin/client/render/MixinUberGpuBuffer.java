package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import org.spongepowered.asm.mixin.Mixin;

import java.nio.ByteBuffer;

@Mixin(UberGpuBuffer.class)
public class MixinUberGpuBuffer<T> {
    /**
     * The staged allocation map is not thread-safe, and the portal view uploads buffers
     * in the middle of a frame while chunk compile tasks may still be adding allocations.
     * Serializing the add and the upload on the buffer keeps the map consistent.
     */
    @WrapMethod(method = "addAllocation")
    private boolean ip_wrapAddAllocation(
        T allocationKey, UberGpuBuffer.UploadCallback<T> callback, ByteBuffer buffer,
        Operation<Boolean> original
    ) {
        synchronized (this) {
            return original.call(allocationKey, callback, buffer);
        }
    }
    
    /**
     * An upload that hits a corrupted entry leaves the staged map uncleared.
     * The next upload frees the previous allocation of every staged key first,
     * so retrying on the next frame is safe.
     */
    @WrapMethod(method = "uploadStagedAllocations")
    private boolean ip_wrapUploadStagedAllocations(
        GpuDevice gpuDevice, StagingBuffer.Uploader uploader,
        Operation<Boolean> original
    ) {
        synchronized (this) {
            try {
                return original.call(gpuDevice, uploader);
            }
            catch (NullPointerException e) {
                return false;
            }
        }
    }
}
