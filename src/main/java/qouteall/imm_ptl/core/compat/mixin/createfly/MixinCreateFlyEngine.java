package qouteall.imm_ptl.core.compat.mixin.createfly;

import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.CreateFlyPortalCompat;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Pseudo
@Mixin(targets = "com.zurrtum.create.client.flywheel.backend.engine.EngineImpl", remap = false)
public class MixinCreateFlyEngine {
    @Unique
    private static final double iPortals$MAX_PORTAL_VIEW_DISTANCE = 16384;
    
    @Shadow
    private BlockPos renderOrigin;
    
    @Inject(method = "updateRenderOrigin", require = 0, at = @At("HEAD"), cancellable = true)
    private void iPortals$keepOriginOfOuterView(Camera camera, CallbackInfoReturnable<Boolean> cir) {
        if (PortalRendering.isRendering()
            && renderOrigin.closerToCenterThan(camera.position(), iPortals$MAX_PORTAL_VIEW_DISTANCE)
        ) {
            cir.setReturnValue(false);
        }
    }
    
    @Inject(method = {"render", "renderCrumbling"}, require = 0, at = @At("HEAD"))
    private void iPortals$beginDraw(CallbackInfo ci) {
        CreateFlyPortalCompat.beginDraw();
    }
    
    @Inject(method = {"render", "renderCrumbling"}, require = 0, at = @At("RETURN"))
    private void iPortals$endDraw(CallbackInfo ci) {
        CreateFlyPortalCompat.endDraw();
    }
}
