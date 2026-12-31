package qouteall.imm_ptl.core.platform_specific.mixin.client;

import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.platform_specific.IEFabricRenderContextHolder;

// Gives each level renderer access to the render context that Fabric keeps for it.
@Mixin(value = LevelRenderContextImpl.class, remap = false)
public class MixinFabricLevelRenderContext {
    @Inject(method = "prepare", at = @At("TAIL"))
    private void ip_onPrepare(
        CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) LevelRenderer levelRenderer
    ) {
        ((IEFabricRenderContextHolder) levelRenderer)
            .ip_setFabricRenderContext((LevelRenderContextImpl) (Object) this);
    }
}
