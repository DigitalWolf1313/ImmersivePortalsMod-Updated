package qouteall.imm_ptl.core.mixin.common.chunk_sync;

import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class MixinServerPlayer_ChunkSync {
    // VMP sets the view by itself, which would make vanilla queue chunks on the connection's sender.
    @Inject(method = "setChunkTrackingView", at = @At("HEAD"), cancellable = true)
    private void ip_keepViewEmpty(ChunkTrackingView view, CallbackInfo ci) {
        if (view != ChunkTrackingView.EMPTY) {
            ci.cancel();
        }
    }
}
