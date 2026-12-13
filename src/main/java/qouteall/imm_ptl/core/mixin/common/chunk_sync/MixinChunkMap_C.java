package qouteall.imm_ptl.core.mixin.common.chunk_sync;

import com.mojang.datafixers.util.Either;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.ProcessorHandle;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.chunk_loading.PlayerChunkLoading;
import qouteall.imm_ptl.core.ducks.IEChunkMap;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@Mixin(value = ChunkMap.class, priority = 1100)
public abstract class MixinChunkMap_C implements IEChunkMap {
    
    @Shadow
    int viewDistance;
    
    @Shadow
    @Final
    private ServerLevel level;
    
    @Shadow
    protected abstract ChunkHolder getVisibleChunkIfPresent(long chunkPosLong);
    
    @Shadow
    @Final
    private ThreadedLevelLightEngine lightEngine;
    
    @Shadow
    @Final
    private ProcessorHandle<ChunkTaskPriorityQueueSorter.Message<Runnable>> mainThreadMailbox;
    
    @Override
    public int ip_getPlayerViewDistance(ServerPlayer player) {
        // Vanilla 1.20.1 does not record the client's requested view distance.
        return viewDistance;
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
     * @author qouteall
     * @reason Make mod incompatibility fail fast.
     * The packets are sent by {@link PlayerChunkLoading}.
     */
    @Overwrite
    private void playerLoadedChunk(
        ServerPlayer player, MutableObject<ClientboundLevelChunkWithLightPacket> cachedDataPacket, LevelChunk chunk
    ) {
    
    }
    
    /**
     * Packets will be sent by {@link PlayerChunkLoading}.
     */
    @Inject(
        method = "updateChunkTracking",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onUpdateChunkTracking(
        ServerPlayer player, ChunkPos chunkPos,
        MutableObject<ClientboundLevelChunkWithLightPacket> packetCache,
        boolean wasLoaded, boolean load, CallbackInfo ci
    ) {
        ci.cancel();
    }
    
    @Inject(
        method = "getPlayers",
        at = @At("HEAD"),
        cancellable = true
    )
    public void getPlayers(ChunkPos pos, boolean boundaryOnly, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        cir.setReturnValue(
            ImmPtlChunkTracking.getPlayersViewingChunk(this.level.dimension(), pos.x, pos.z, boundaryOnly)
        );
    }
    
    @Inject(
        method = "Lnet/minecraft/server/level/ChunkMap;prepareTickingChunk(Lnet/minecraft/server/level/ChunkHolder;)Ljava/util/concurrent/CompletableFuture;",
        at = @At("RETURN")
    )
    private void onCreateTickingFuture(
        ChunkHolder chunkHolder,
        CallbackInfoReturnable<CompletableFuture<Either<LevelChunk, ChunkHolder.ChunkLoadingFailure>>> cir
    ) {
        CompletableFuture<Either<LevelChunk, ChunkHolder.ChunkLoadingFailure>> future = cir.getReturnValue();
        
        future.thenAcceptAsync(
            either -> either.mapLeft(chunk -> {
                ImmPtlChunkTracking.onChunkProvidedDeferred(chunk);
                return Either.left(chunk);
            }),
            runnable -> this.mainThreadMailbox.tell(ChunkTaskPriorityQueueSorter.message(chunkHolder, runnable))
        );
    }
}
