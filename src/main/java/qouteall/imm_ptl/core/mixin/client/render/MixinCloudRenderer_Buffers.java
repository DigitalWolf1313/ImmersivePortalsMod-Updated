package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPCloudBuffers;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(CloudRenderer.class)
public class MixinCloudRenderer_Buffers {
    @Shadow
    @Final
    private MappableRingBuffer ubo;
    
    // A portal view uses its own cloud uniform buffer, see IPCloudBuffers.
    // The buffer is written in the public prepare and bound in the private render.
    @Inject(
        method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V",
        at = @At("HEAD")
    )
    private void ip_onPrepareHead(CallbackInfo ci) {
        if (WorldRenderInfo.isRendering()) {
            IPCloudBuffers.acquire();
        }
        else {
            IPCloudBuffers.releaseCurrent();
        }
    }
    
    // Each view binds the buffer that it prepared, even when a nested portal view prepared after it.
    // The main view binds the vanilla buffer.
    @Inject(
        method = "render(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
        at = @At("HEAD")
    )
    private void ip_onRenderHead(CallbackInfo ci) {
        IPCloudBuffers.selectForLayer(WorldRenderInfo.getRenderingLayer());
    }
    
    // The same method also calls currentBuffer on the cell buffer, so the buffer is compared.
    @WrapOperation(
        method = {
            "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V",
            "render(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"
        )
    )
    private GpuBuffer ip_useOwnUboForPortalView(MappableRingBuffer instance, Operation<GpuBuffer> original) {
        if (instance == this.ubo && IPCloudBuffers.getCurrent() != null) {
            return IPCloudBuffers.getCurrent();
        }
        return original.call(instance);
    }
    
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_onEndFrame(CallbackInfo ci) {
        IPCloudBuffers.onEndFrame();
    }
}
