package qouteall.imm_ptl.core.platform_specific.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.impl.client.rendering.LevelRendererExtensions;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Mixin(LevelExtractor.class)
public class MixinFabricLevelExtractor {
    // Fabric API prepares the extraction context of the level extractor in the game renderer's extract.
    // Each client world has its own level extractor, and a portal view extracts the level
    // without going through that method, so the context of its extractor would have no delta tracker.
    // The context is prepared here instead, which makes END_EXTRACTION listeners work in portal views.
    @Inject(method = "extract", at = @At("HEAD"), require = 0)
    private void ip_prepareFabricExtractionContext(
        DeltaTracker deltaTracker, Camera camera, float worldPartialTicks, CallbackInfo ci
    ) {
        if (PortalRendering.isRendering()) {
            ((LevelRendererExtensions) (Object) this).fabric_prepareLevelExtractionContext(deltaTracker);
        }
    }
    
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
