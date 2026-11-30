package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.storage.QueuedSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.sodium_compatibility.IESodiumQueuedSectionStorage;

// Sodium ends the read phase when a view consumes the result of its cull task.
// A view that is not rendered never consumes it, and the views of a manager overlap in time,
// so the read phase would never end and the queued section changes would never be applied.
// The render section manager ends the read phase when no cull task of any view is running.
@Mixin(value = QueuedSectionStorage.class, remap = false)
public class MixinSodiumQueuedSectionStorage implements IESodiumQueuedSectionStorage {
    @Unique
    private boolean ip_endingByManager = false;
    
    @Inject(method = "endSafeReadPhase", at = @At("HEAD"), cancellable = true)
    private void ip_onEndSafeReadPhase(CallbackInfo ci) {
        if (!ip_endingByManager) {
            ci.cancel();
        }
    }
    
    @Override
    public void ip_endSafeReadPhase() {
        ip_endingByManager = true;
        try {
            ((QueuedSectionStorage) (Object) this).endSafeReadPhase();
        }
        finally {
            ip_endingByManager = false;
        }
    }
}
