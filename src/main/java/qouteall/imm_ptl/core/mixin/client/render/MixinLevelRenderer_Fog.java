package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPFogBuffers;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.PortalFogOverlay;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(FogRenderer.class)
public class MixinLevelRenderer_Fog {
    @Shadow
    private static boolean fogEnabled;
    
    @Inject(
        method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V",
        at = @At("HEAD")
    )
    private void ip_transformPortalFogDistance(FogData fog, CallbackInfo ci) {
        fog.environmentalStart = MyRenderHelper.transformFogDistance(fog.environmentalStart);
        fog.environmentalEnd = MyRenderHelper.transformFogDistance(fog.environmentalEnd);
        fog.renderDistanceStart = MyRenderHelper.transformFogDistance(fog.renderDistanceStart);
        fog.renderDistanceEnd = MyRenderHelper.transformFogDistance(fog.renderDistanceEnd);
        
        PortalFogOverlay.recordWorldFog(
            fogEnabled, fog.color,
            fog.environmentalStart, fog.environmentalEnd,
            fog.renderDistanceStart, fog.renderDistanceEnd,
            fog.skyEnd, fog.cloudEnd
        );
    }
    
    // A portal view writes its fog into its own buffer, see IPFogBuffers.
    @WrapOperation(
        method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"
        )
    )
    private GpuBuffer ip_useOwnBufferForPortalViewSetup(MappableRingBuffer instance, Operation<GpuBuffer> original) {
        if (WorldRenderInfo.isRendering()) {
            return IPFogBuffers.acquireForSetup();
        }
        return original.call(instance);
    }
    
    @WrapOperation(
        method = "getBuffer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"
        )
    )
    private GpuBuffer ip_useOwnBufferForPortalView(MappableRingBuffer instance, Operation<GpuBuffer> original) {
        if (WorldRenderInfo.isRendering() && IPFogBuffers.getCurrent() != null) {
            return IPFogBuffers.getCurrent();
        }
        return original.call(instance);
    }
    
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_onEndFrame(CallbackInfo ci) {
        IPFogBuffers.onEndFrame();
    }
}
