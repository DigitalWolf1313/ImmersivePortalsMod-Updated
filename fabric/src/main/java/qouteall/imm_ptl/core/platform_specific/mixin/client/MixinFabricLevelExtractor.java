package qouteall.imm_ptl.core.platform_specific.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.ClientWorldLoader;

@Mixin(LevelExtractor.class)
public class MixinFabricLevelExtractor {
    // Fabric API fires the event from a handler it injects into allChanged.
    // Mixin mangles the handler name, so the method is matched by regex.
    // It does nothing when Fabric API has no such handler, hence require = 0.
    @WrapOperation(
        method = "/fabric-rendering-v1.onReload/",
        at = @At(
            value = "INVOKE",
            target = "Lnet/fabricmc/fabric/api/client/rendering/v1/InvalidateRenderStateCallback;onInvalidate()V"
        ),
        require = 0
    )
    private void skipInvalidateEventWhenCreatingClientWorld(
        InvalidateRenderStateCallback invoker, Operation<Void> original
    ) {
        if (ClientWorldLoader.getIsCreatingClientWorld()) {
            return;
        }

        original.call(invoker);
    }
}
