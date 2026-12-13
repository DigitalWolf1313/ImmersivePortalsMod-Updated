package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.HashMap;
import java.util.Map;

@Mixin(SkyRenderer.class)
public class MixinSkyRenderer {
    @Shadow
    @Final
    private static int SKY_OCCLUDER_UBO_SIZE;
    
    // Portal views use one constant buffer for each pair of occluder angles.
    // Rotating the vanilla ring buffer three times in one submit crashes on an unsubmitted fence.
    @Unique
    private final Map<Vector2f, GpuBuffer> ip_occluderBuffers = new HashMap<>();
    
    @Unique
    private final Vector2f ip_occluderAngles = new Vector2f();
    
    @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
    private void ip_onPrepare(SkyRenderState state, CallbackInfo ci) {
        if (WorldRenderInfo.isRendering()) {
            ci.cancel();
        }
    }
    
    @Inject(method = "render", at = @At("HEAD"))
    private void ip_onRender(
        SkyRenderState state, RenderPass renderPass, Vector4f fogColor, CallbackInfo ci
    ) {
        ip_occluderAngles.set(state.occluderStartAngle, state.occluderEndAngle);
    }
    
    @WrapOperation(
        method = "renderSkyOccluder",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"
        )
    )
    private GpuBuffer ip_useOwnOccluderBuffer(MappableRingBuffer instance, Operation<GpuBuffer> original) {
        if (!WorldRenderInfo.isRendering()) {
            return original.call(instance);
        }
        
        GpuBuffer buffer = ip_occluderBuffers.get(ip_occluderAngles);
        if (buffer == null) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                buffer = RenderSystem.getDevice().createBuffer(
                    () -> "imm_ptl sky occluder UBO",
                    GpuBuffer.USAGE_UNIFORM,
                    Std140Builder.onStack(stack, SKY_OCCLUDER_UBO_SIZE)
                        .putFloat(ip_occluderAngles.x)
                        .putFloat(ip_occluderAngles.y)
                        .get()
                );
            }
            ip_occluderBuffers.put(new Vector2f(ip_occluderAngles), buffer);
        }
        return buffer;
    }
    
    @Inject(method = "close", at = @At("HEAD"))
    private void ip_onClose(CallbackInfo ci) {
        ip_occluderBuffers.values().forEach(GpuBuffer::close);
        ip_occluderBuffers.clear();
    }
    
    // Vanilla compares the player's eye height with the minimum height of the rendered dimension.
    // In a portal view the player is in another dimension, so the virtual camera height is used instead.
    @Inject(method = "isBelowMinY", at = @At("HEAD"), cancellable = true)
    private void ip_onIsBelowMinY(
        float partialTick, ClientLevel level, CallbackInfoReturnable<Boolean> cir
    ) {
        if (!WorldRenderInfo.isRendering()) {
            return;
        }
        
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
        cir.setReturnValue(cameraPos.y < level.getMinY());
    }
}
