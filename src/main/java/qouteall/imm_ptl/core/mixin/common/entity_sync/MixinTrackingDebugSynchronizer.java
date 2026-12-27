package qouteall.imm_ptl.core.mixin.common.entity_sync;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.debug.DebugSubscription;
import net.minecraft.util.debug.TrackingDebugSynchronizer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Vanilla only syncs debug values to the players in the level.
 * Portals also show the entities of other dimensions.
 */
@Mixin(TrackingDebugSynchronizer.class)
public abstract class MixinTrackingDebugSynchronizer {
    @Shadow
    @Final
    protected DebugSubscription<?> subscription;
    
    @Shadow
    @Final
    private Set<UUID> subscribedPlayers;
    
    // These subscribers are in this level and have received its chunk values.
    @Unique
    private final Set<UUID> ip_localSubscribers = new HashSet<>();
    
    @Shadow
    public abstract void startTrackingChunk(ServerPlayer player, ChunkPos chunkPos);
    
    @Shadow
    public abstract void startTrackingEntity(ServerPlayer player, Entity entity);
    
    @Shadow
    protected abstract void pollAndSendUpdates(ServerLevel level);
    
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void ip_tickWithAllPlayers(ServerLevel level, CallbackInfo ci) {
        ci.cancel();
        
        var playerList = level.getServer().getPlayerList();
        for (ServerPlayer player : playerList.getPlayers()) {
            UUID id = player.getUUID();
            if (!player.debugSubscriptions().contains(subscription)) {
                subscribedPlayers.remove(id);
                ip_localSubscribers.remove(id);
                continue;
            }
            
            if (subscribedPlayers.add(id)) {
                PacketRedirection.withForceRedirect(level, () ->
                    level.getChunkSource().chunkMap.forEachEntityTrackedBy(
                        player, entity -> startTrackingEntity(player, entity)
                    )
                );
            }
            
            // Chunk and block values are keyed by position only, so other dimensions must not get them.
            if (player.level() != level) {
                ip_localSubscribers.remove(id);
            }
            else if (ip_localSubscribers.add(id)) {
                PacketRedirection.withForceRedirect(level, () ->
                    ImmPtlChunkTracking.forEachChunkLoadedToPlayer(
                        player, level.dimension(),
                        chunkPos -> startTrackingChunk(player, chunkPos)
                    )
                );
            }
        }
        
        subscribedPlayers.removeIf(id -> playerList.getPlayer(id) == null);
        ip_localSubscribers.retainAll(subscribedPlayers);
        
        if (!subscribedPlayers.isEmpty()) {
            pollAndSendUpdates(level);
        }
    }
}
