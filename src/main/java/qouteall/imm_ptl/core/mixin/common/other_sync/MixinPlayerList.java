package qouteall.imm_ptl.core.mixin.common.other_sync;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;
import qouteall.q_misc_util.Helper;

import java.util.Set;

@Mixin(value = PlayerList.class, priority = 800)
public class MixinPlayerList {
    @Shadow
    @Final
    private MinecraftServer server;
    
    @Inject(method = "Lnet/minecraft/server/players/PlayerList;sendLevelInfo(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;)V", at = @At("RETURN"))
    private void onSendWorldInfo(ServerPlayer player, ServerLevel world, CallbackInfo ci) {
        if (!ServerTeleportationManager.of(player.level().getServer()).isFiringMyChangeDimensionEvent) {
            GlobalPortalStorage.onPlayerLoggedIn(player);
        }
    }
    
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void onOnPlayerConnect(
        Connection connection, ServerPlayer player,
        CommonListenerCookie commonListenerCookie, CallbackInfo ci
    ) {
        ImmPtlChunkTracking.immediatelyUpdateForPlayer(player);
        
        // debug
        Helper.LOGGER.info("Player login {} {}", player.level().getGameTime(), player);
    }
    
    @SuppressWarnings("unchecked")
    @WrapOperation(
        method = {
            "broadcastAll(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/resources/ResourceKey;)V",
            "broadcast"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
        )
    )
    private void ip_redirectDimensionBroadcast(
        ServerGamePacketListenerImpl connection, Packet<?> packet, Operation<Void> original,
        @Local(argsOnly = true) ResourceKey<Level> dimension
    ) {
        original.call(connection, PacketRedirection.createRedirectedMessage(
            server, dimension, (Packet<ClientGamePacketListener>) packet
        ));
    }
    
    /**
     * correct the player reference, so that in
     * {@link qouteall.imm_ptl.core.mixin.common.position_sync.MixinServerGamePacketListenerImpl#teleport(double, double, double, float, float, Set)}
     * the player's dimension will be correct
     */
    @Redirect(
        method = "respawn",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;restoreFrom(Lnet/minecraft/server/level/ServerPlayer;Z)V"
        )
    )
    private void onRestoreFrom(ServerPlayer newPlayer, ServerPlayer that, boolean keepEverything) {
        newPlayer.restoreFrom(that, keepEverything);
        
        newPlayer.connection.player = newPlayer;
    }
    
    // Vanilla sends to the players of the dimension within range.
    // These two handlers also pass the players that see the position through a portal.

    @ModifyExpressionValue(
        method = "broadcast",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;dimension()Lnet/minecraft/resources/ResourceKey;"
        )
    )
    private ResourceKey<Level> ip_passRemoteViewerDimension(
        ResourceKey<Level> original,
        @Local ServerPlayer player,
        @Local(argsOnly = true, ordinal = 0) double x,
        @Local(argsOnly = true, ordinal = 2) double z,
        @Local(argsOnly = true, ordinal = 3) double range,
        @Local(argsOnly = true) ResourceKey<Level> dimension
    ) {
        return ip_isRemoteViewer(player, dimension, x, z, range) ? dimension : original;
    }
    
    @Definition(id = "range", local = @Local(type = double.class, argsOnly = true, ordinal = 3))
    @Expression("? < range * range")
    @ModifyExpressionValue(method = "broadcast", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean ip_passRemoteViewerDistance(
        boolean original,
        @Local ServerPlayer player,
        @Local(argsOnly = true, ordinal = 0) double x,
        @Local(argsOnly = true, ordinal = 2) double z,
        @Local(argsOnly = true, ordinal = 3) double range,
        @Local(argsOnly = true) ResourceKey<Level> dimension
    ) {
        return original || ip_isRemoteViewer(player, dimension, x, z, range);
    }
    
    @Unique
    private static boolean ip_isRemoteViewer(
        ServerPlayer player, ResourceKey<Level> dimension, double x, double z, double range
    ) {
        ChunkPos chunkPos = ChunkPos.containing(BlockPos.containing(x, 0, z));
        
        return ImmPtlChunkTracking.isPlayerWatchingChunkRemotely(
            player, dimension, chunkPos.x(), chunkPos.z(),
            record -> record.distanceToSource * 16 <= range + 16
        );
    }
}
