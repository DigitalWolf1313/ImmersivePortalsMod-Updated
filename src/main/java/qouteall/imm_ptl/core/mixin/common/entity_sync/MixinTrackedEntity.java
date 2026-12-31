package qouteall.imm_ptl.core.mixin.common.entity_sync;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.compat.SampPhysicsInterface;
import qouteall.imm_ptl.core.ducks.IEEntityTrackerEntry;
import qouteall.imm_ptl.core.ducks.IETrackedEntity;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

//NOTE must redirect all packets about entities
@SuppressWarnings({"JavadocReference", "resource"})
@Mixin(ChunkMap.TrackedEntity.class)
public abstract class MixinTrackedEntity implements IETrackedEntity {
    @Shadow
    @Final
    private ServerEntity serverEntity;
    @Shadow
    @Final
    private Entity entity;
    
    @Shadow
    public abstract void broadcastRemoved();
    
    @Shadow
    public abstract void removePlayer(ServerPlayer player);
    
    @Shadow
    protected abstract int getEffectiveRange();
    
    @Shadow
    @Final
    private Set<ServerPlayerConnection> seenBy;
    
    @Shadow
    private SectionPos lastSectionPos;
    
    @Shadow
    public abstract void updatePlayers(List<ServerPlayer> players);
    
    // Vanilla does the tracking.
    // The packets it sends, including those of other mods' hooks, belong to the entity's dimension.
    @WrapMethod(method = "updatePlayer")
    private void ip_redirectUpdatePlayer(ServerPlayer player, Operation<Void> original) {
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(player)
        );
    }
    
    @WrapMethod(method = "sendToTrackingPlayers")
    private void ip_redirectSend(Packet<?> packet, Operation<Void> original) {
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(packet)
        );
    }
    
    @WrapMethod(method = "sendToTrackingPlayersFiltered")
    private void ip_redirectSendFiltered(
        Packet<?> packet, Predicate<ServerPlayer> predicate, Operation<Void> original
    ) {
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(packet, predicate)
        );
    }
    
    @WrapMethod(method = "sendToTrackingPlayersAndSelf")
    private void ip_redirectSendAndSelf(Packet<?> packet, Operation<Void> original) {
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(packet)
        );
    }
    
    // This is the range comparison of {@code updatePlayer}.
    // Vanilla's result only applies within one dimension, and portal viewers also pass.
    @Expression("? <= ?")
    @ModifyExpressionValue(method = "updatePlayer", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean ip_isInRange(boolean original, @Local(argsOnly = true) ServerPlayer player) {
        if (original && player.level() == entity.level()) {
            return true;
        }
        
        int effectiveRange = getEffectiveRange();
        Predicate<ImmPtlChunkTracking.PlayerWatchRecord> inRange =
            record -> record.distanceToSource * 16 + 8 <= effectiveRange;
        ResourceKey<Level> dimension = entity.level().dimension();
        ChunkPos chunkPos = entity.chunkPosition();
        
        if (SampPhysicsInterface.invoker.isPodChunk(entity.level(), chunkPos)) {
            return true;
        }
        
        // Portals stay tracked in the corners of the view, where vanilla's circular range ends,
        // because a large portal can be visible while its center is out of range.
        if (entity instanceof Portal) {
            return ImmPtlChunkTracking.isPlayerWatchingChunk(
                player, dimension, chunkPos.x(), chunkPos.z(), inRange
            );
        }
        
        return ImmPtlChunkTracking.isPlayerWatchingChunkRemotely(
            player, dimension, chunkPos.x(), chunkPos.z(), inRange
        );
    }
    
    @Override
    public Entity ip_getEntity() {
        return entity;
    }
    
    /**
     * Vanilla only updates the players of the entity's dimension, and only when something moves.
     * Portals let other players see the entity, and can change its visibility at any time.
     */
    @Override
    public void ip_updateEntityTrackingStatus() {
        var watchRecords = ImmPtlChunkTracking.getWatchRecordForChunk(
            entity.level().dimension(),
            entity.chunkPosition().x(), entity.chunkPosition().z()
        );
        
        List<ServerPlayer> players = new ArrayList<>();
        if (watchRecords != null) {
            players.addAll(watchRecords.keySet());
        }
        if (SampPhysicsInterface.invoker.isPodChunk(entity.level(), entity.chunkPosition())) {
            players.addAll(((ServerLevel) entity.level()).getChunkSource().chunkMap
                .getPlayers(entity.chunkPosition(), false));
        }
        for (ServerPlayerConnection connection : seenBy) {
            ServerPlayer player = connection.getPlayer();
            if (!players.contains(player)) {
                players.add(player);
            }
        }
        
        updatePlayers(players);
    }
        @Override
    public void ip_onDimensionRemove() {
        for (ServerPlayerConnection connection : List.copyOf(seenBy)) {
            removePlayer(connection.getPlayer());
        }
    }
    
    @Override
    public void ip_resendSpawnPacketToTrackers() {
        // avoid sending wrong position delta update packet
        ((IEEntityTrackerEntry) serverEntity).ip_updateTrackedEntityPosition();
        
        Packet spawnPacket = entity.getAddEntityPacket(serverEntity);
        Packet<ClientGamePacketListener> redirected = PacketRedirection.createRedirectedMessage(
            entity.level().getServer(),
            entity.level().dimension(), spawnPacket
        );
        seenBy.forEach(handler -> {
            handler.send(redirected);
        });
    }
    
    @Override
    public void ip_stopTrackingToAllPlayers() {
        broadcastRemoved();
    }
    
    @Override
    public void ip_sendChanges() {
        serverEntity.sendChanges();
    }
    
    @Override
    public void ip_onPortalTeleport() {
        // The portal RPC already supplies the absolute destination.
        // Future movement deltas must start there instead of repeating the teleport.
        ((IEEntityTrackerEntry) serverEntity).ip_updateTrackedEntityPosition();
        entity.needsSync = true;
    }
    
    @Override
    public SectionPos ip_getLastSectionPos() {
        return lastSectionPos;
    }
    
    @Override
    public void ip_setLastSectionPos(SectionPos arg) {
        lastSectionPos = arg;
    }
    
}
