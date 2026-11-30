package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPCGlobal;

@Mixin(value = LevelRenderer.class, priority = 900)
public class MixinLevelRenderer_BeforeIris {
    // Runs in the main pass right before the translucent terrain is drawn.
    // The low priority makes it run before Iris's translucent hook.
    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(value = "CONSTANT", args = "stringValue=translucentTerrain")
    )
    private void iris$beginTranslucents(CallbackInfo ci, @Local(argsOnly = true) Matrix4fc modelView) {
        IPCGlobal.renderer.onBeginIrisTranslucentRendering(new Matrix4f(modelView));
    }
}
