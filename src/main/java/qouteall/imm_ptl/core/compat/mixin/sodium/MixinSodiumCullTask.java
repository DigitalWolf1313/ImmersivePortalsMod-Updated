package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.async.CullTask;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumPortalCullInfo;
import qouteall.imm_ptl.core.render.FrustumCuller;

@Mixin(value = CullTask.class, remap = false)
public class MixinSodiumCullTask {
    @Unique
    private @Nullable SodiumPortalCullInfo ip_cullInfo;
    
    // The culler of the view that the task is for. It is also set for outer view tasks.
    @Unique
    private @Nullable FrustumCuller ip_frustumCuller;
    
    // The task is created on the main thread while its view is being rendered.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void ip_captureCullInfo(CallbackInfo ci) {
        ip_cullInfo = SodiumPortalCullInfo.captureOnMainThread();
        ip_frustumCuller = SodiumInterface.frustumCuller;
        SodiumInterface.lastSectionSearchWasForPortal = ip_cullInfo != null;
    }
    
    @Inject(method = "runTask", at = @At("HEAD"))
    private void ip_enterTask(CallbackInfoReturnable<?> cir) {
        SodiumPortalCullInfo.ACTIVE.set(ip_cullInfo);
        SodiumInterface.enterCullTask(ip_frustumCuller);
    }
    
    @Inject(method = "runTask", at = @At("RETURN"))
    private void ip_exitTask(CallbackInfoReturnable<?> cir) {
        SodiumPortalCullInfo.ACTIVE.remove();
        SodiumInterface.exitCullTask();
    }
}
