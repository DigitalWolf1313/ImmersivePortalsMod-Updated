package qouteall.imm_ptl.core.mixin.common.entity_sync;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEEntityTrackerEntry;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.Portal;

@Mixin(value = ServerEntity.class, priority = 1200)
public abstract class MixinServerEntity implements IEEntityTrackerEntry {
    @Shadow
    @Final
    private Entity entity;
    
    @Shadow
    @Final
    private VecDeltaCodec positionCodec;
    
    @Shadow
    @Final
    private static Logger LOGGER;
    
    // VMP also calls this outside ChunkMap#tick, for example while it removes a player.
    @WrapMethod(method = "sendChanges")
    private void ip_redirectSendChanges(Operation<Void> original) {
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call()
        );
    }
    
    @WrapMethod(method = "removePairing")
    private void ip_redirectRemovePairing(ServerPlayer player, Operation<Void> original) {
        if (IPGlobal.entityUntrackDebug) {
            LOGGER.info("Entity remove packet sent {} {}", entity.level().getGameTime(), entity);
        }
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(player)
        );
    }
    
    @WrapMethod(method = "addPairing")
    private void ip_redirectAddPairing(ServerPlayer player, Operation<Void> original) {
        if (IPGlobal.entityTrackDebug) {
            LOGGER.info("Entity add packet sent {} {}", entity.level().getGameTime(), entity);
        }
        PacketRedirection.withForceRedirect(
            (ServerLevel) entity.level(), () -> original.call(player)
        );
    }
    
    @Redirect(
        method = "Lnet/minecraft/server/level/ServerEntity;broadcastAndSend(Lnet/minecraft/network/protocol/Packet;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
        )
    )
    private void onSendToWatcherAndSelf(
        ServerGamePacketListenerImpl serverPlayNetworkHandler,
        Packet packet
    ) {
        PacketRedirection.sendRedirectedPacket(serverPlayNetworkHandler, packet, entity.level().dimension());
    }
    
    /**
     * It encodes position into 1/4096 units. That precision is not enough for portals.
     * The portal position is synced in {@link Portal#reloadAndSyncToClient()}
     */
    @Inject(
        method = "sendChanges",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onSendChanges(CallbackInfo ci) {
        if (entity instanceof Portal) {
            ci.cancel();
        }
    }
    
    @Override
    public void ip_updateTrackedEntityPosition() {
        positionCodec.setBase(entity.trackingPosition());
    }
}
