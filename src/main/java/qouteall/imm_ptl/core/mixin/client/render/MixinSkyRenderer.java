package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(SkyRenderer.class)
public class MixinSkyRenderer {
    // Vanilla compares the player's height with the horizon height of the rendered dimension.
    // In a portal view the player is in another dimension, so the virtual camera height is used instead.
    @Inject(method = "shouldRenderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void ip_onShouldRenderDarkDisc(
        float partialTick, ClientLevel level, CallbackInfoReturnable<Boolean> cir
    ) {
        if (!WorldRenderInfo.isRendering()) {
            return;
        }
        
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        cir.setReturnValue(cameraPos.y - level.getLevelData().getHorizonHeight(level) < 0.0);
    }
}
