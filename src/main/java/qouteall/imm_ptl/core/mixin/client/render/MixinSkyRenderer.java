package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(SkyRenderer.class)
public class MixinSkyRenderer {
    @Shadow
    @Final
    @Mutable
    private RenderTarget renderTarget;
    
    // The sky renderer keeps the render target that was current when it was created.
    // Portal views swap the main render target, so the sky must be drawn into the current one.
    @Inject(method = "render", at = @At("HEAD"))
    private void ip_useCurrentMainTarget(GpuBufferSlice skyFog, SkyRenderState state, CallbackInfo ci) {
        renderTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
    
    // Vanilla compares the player's height with the horizon height of the rendered dimension.
    // In a portal view the player is in another dimension, so the virtual camera height is used instead.
    @Inject(method = "shouldRenderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void ip_onShouldRenderDarkDisc(
        float partialTick, ClientLevel level, CallbackInfoReturnable<Boolean> cir
    ) {
        if (!WorldRenderInfo.isRendering()) {
            return;
        }
        
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
        cir.setReturnValue(cameraPos.y - level.getLevelData().getHorizonHeight(level) < 0.0);
    }
}
