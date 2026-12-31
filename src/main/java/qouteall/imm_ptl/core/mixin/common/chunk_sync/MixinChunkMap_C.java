package qouteall.imm_ptl.core.mixin.common.chunk_sync;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.chunk_loading.PlayerChunkLoading;
import qouteall.imm_ptl.core.ducks.IEChunkMap;

import java.util.List;

@Mixin(value = ChunkMap.class, priority = 1100)
public abstract class MixinChunkMap_C implements IEChunkMap {
    
    @Shadow
    @Final
    private ServerLevel level;
    
    @Shadow
    protected abstract ChunkHolder getVisibleChunkIfPresent(long long_1);
    
    @Shadow
    @Final
    private ThreadedLevelLightEngine lightEngine;
    
    @Shadow
    abstract int getPlayerViewDistance(ServerPlayer serverPlayer);
    
    @Override
    public int ip_getPlayerViewDistance(ServerPlayer player) {
        return getPlayerViewDistance(player);
    }
    
    @Override
    public ServerLevel ip_getWorld() {
        return level;
    }
    
    @Override
    public ThreadedLevelLightEngine ip_getLightingProvider() {
        return lightEngine;
    }
    
    @Override
    public ChunkHolder ip_getChunkHolder(long chunkPosLong) {
        return getVisibleChunkIfPresent(chunkPosLong);
    }
    
    /**
     * Chunks are queued and sent through {@link PlayerChunkLoading}.
     * Cancelling this keeps every vanilla tracking view empty,
     * so {@code ChunkMap#onChunkReadyToSend} queues no chunks for any player.
     * Vanilla readers of the view are answered from the watch records instead.
     */
    @Inject(
        method = "applyChunkTrackingView",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onUpdateChunkTracking(
        ServerPlayer serverPlayer, ChunkTrackingView chunkTrackingView, CallbackInfo ci
    ) {
        ci.cancel();
    }
    
    // VMP calls these two directly from its own player area map.
    // The connection's sender would resend chunks of the player's dimension,
    // and its forget packets would unload chunks of the dimension the client is in.

    @Inject(
        method = "markChunkPendingToSend(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/ChunkPos;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void ip_cancelMarkChunkPendingToSend(ServerPlayer player, ChunkPos pos, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "dropChunk", at = @At("HEAD"), cancellable = true)
    private static void ip_cancelDropChunk(ServerPlayer player, ChunkPos pos, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "onChunkReadyToSend", at = @At("TAIL"))
    private void ip_onChunkReadyToSend(ChunkHolder chunkHolder, LevelChunk chunk, CallbackInfo ci) {
        ImmPtlChunkTracking.onChunkReadyToSend(chunk);
    }
    
    @ModifyReturnValue(method = "isChunkTracked", at = @At("RETURN"))
    private boolean ip_isChunkTracked(boolean original, ServerPlayer player, int chunkX, int chunkZ) {
        return original ||
            ImmPtlChunkTracking.isPlayerWatchingChunk(player, level.dimension(), chunkX, chunkZ);
    }
    
    @Inject(
        method = "getPlayers",
        at = @At("HEAD"),
        cancellable = true
    )
    public void getPlayers(ChunkPos pos, boolean boundaryOnly, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        cir.setReturnValue(ImmPtlChunkTracking.getPlayersViewingChunk(this.level.dimension(), pos.x(), pos.z(), boundaryOnly));
    }
}
