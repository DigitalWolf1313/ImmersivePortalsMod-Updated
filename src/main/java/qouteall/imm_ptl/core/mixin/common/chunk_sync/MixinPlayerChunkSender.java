package qouteall.imm_ptl.core.mixin.common.chunk_sync;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.debug.LevelDebugSynchronizers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.chunk_loading.PlayerChunkLoading;
import qouteall.imm_ptl.core.network.PacketRedirection;

/**
 * {@link PlayerChunkLoading} holds one sender per dimension.
 * The connection's own sender only has the chunks that other mods queue on it.
 */
@Mixin(PlayerChunkSender.class)
public class MixinPlayerChunkSender {
    // Vanilla ticks the connection's sender, which drives the per-dimension senders.
    @Inject(method = "sendNextChunks", at = @At("HEAD"))
    private void ip_sendOtherSenders(ServerPlayer player, CallbackInfo ci) {
        if (PlayerChunkLoading.getSendingLevel() == null) {
            ImmPtlChunkTracking.getPlayerInfo(player).doChunkSending(player, null);
        }
    }
    
    @ModifyExpressionValue(
        method = "sendNextChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;level()Lnet/minecraft/server/level/ServerLevel;"
        )
    )
    private ServerLevel ip_useSendingLevel(ServerLevel original) {
        ServerLevel level = PlayerChunkLoading.getSendingLevel();
        return level != null ? level : original;
    }
    
    @ModifyExpressionValue(
        method = "sendNextChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"
        )
    )
    private ChunkPos ip_useSendingCenter(ChunkPos original) {
        ChunkPos center = PlayerChunkLoading.getSendingCenter();
        return center != null ? center : original;
    }
    
    // The batch packets are not redirected, so the client always handles and acknowledges them.
    @WrapOperation(
        method = "sendNextChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
        )
    )
    private void ip_sendBatchPacket(
        ServerGamePacketListenerImpl connection, Packet<?> packet, Operation<Void> original,
        ServerPlayer player
    ) {
        if (packet instanceof ClientboundChunkBatchStartPacket) {
            ImmPtlChunkTracking.getPlayerInfo(player).onBatchStart((PlayerChunkSender) (Object) this);
        }
        PacketRedirection.withForceRedirectDisabled(() -> original.call(connection, packet));
    }
    
    // This runs before the loaders' per-chunk hooks, which may ask whether the chunk is tracked.
    @Inject(method = "sendChunk", at = @At("HEAD"))
    private static void ip_onSendChunk(
        ServerGamePacketListenerImpl connection, ServerLevel level, LevelChunk chunk, CallbackInfo ci
    ) {
        ImmPtlChunkTracking.onChunkSent(connection.player, level.dimension(), chunk.getPos());
    }
    
    // Debug values are keyed by position only, so other dimensions must not get them.
    @WrapWithCondition(
        method = "sendChunk",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/debug/LevelDebugSynchronizers;startTrackingChunk(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/ChunkPos;)V"
        )
    )
    private static boolean ip_onlyTrackOwnDimension(
        LevelDebugSynchronizers synchronizers, ServerPlayer player, ChunkPos pos,
        ServerGamePacketListenerImpl connection, ServerLevel level, LevelChunk chunk
    ) {
        return player.level() == level;
    }
    
    // A dead player still has to forget the chunks of other dimensions.
    @ModifyExpressionValue(
        method = "dropChunk",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isAlive()Z")
    )
    private boolean ip_alsoDropForDeadPlayer(boolean original) {
        return true;
    }
}
