package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.IPRenderSystem;

@Mixin(ProjectionMatrixBuffer.class)
public class MixinPerspectiveProjectionMatrixBuffer {
    @Inject(method = "getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;", at = @At("RETURN"))
    private void ip_recordMatrix(Matrix4f pose, CallbackInfoReturnable<GpuBufferSlice> cir) {
        IPRenderSystem.recordProjectionMatrix(cir.getReturnValue(), pose);
    }
    
    @Inject(method = "getBuffer(Lnet/minecraft/client/renderer/Projection;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;", at = @At("RETURN"))
    private void ip_recordProjection(Projection projection, CallbackInfoReturnable<GpuBufferSlice> cir) {
        IPRenderSystem.recordProjectionMatrix(cir.getReturnValue(), projection.getMatrix(new Matrix4f()));
    }
}
