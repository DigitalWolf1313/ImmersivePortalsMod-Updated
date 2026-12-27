package qouteall.imm_ptl.core.mixin.common.chunk_sync;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;

@Mixin(ServerGamePacketListenerImpl.class)
public class MixinServerGamePacketListenerImpl_ChunkSync {
    @Shadow public ServerPlayer player;
    
    @WrapOperation(
        method = "handleChunkBatchReceived",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/PlayerChunkSender;onChunkBatchReceivedByClient(F)V"
        )
    )
    private void ip_acknowledgeSender(
        PlayerChunkSender connectionSender, float desiredChunksPerTick, Operation<Void> original
    ) {
        PlayerChunkSender sender =
            ImmPtlChunkTracking.getPlayerInfo(player).pollAcknowledgedSender();
        if (sender != null) {
            original.call(sender, desiredChunksPerTick);
        }
    }
}
