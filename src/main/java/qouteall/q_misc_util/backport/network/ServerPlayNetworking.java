package qouteall.q_misc_util.backport.network;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * Handlers are always invoked on the server thread.
 */
public final class ServerPlayNetworking {
    @FunctionalInterface
    public interface PlayPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }
    
    public record Context(ServerPlayer player, PacketSender responseSender) {
        public MinecraftServer server() {
            return player.server;
        }
    }
    
    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(
        CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler
    ) {
        return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(
            type.id(),
            (server, player, listener, buf, sender) -> {
                T payload = PayloadTypeRegistry.<T>decode(PayloadTypeRegistry.playC2S(), type.id(), buf);
                server.execute(() -> handler.receive(payload, new Context(player, sender)));
            }
        );
    }
    
    public static boolean canSend(ServerGamePacketListenerImpl listener, CustomPacketPayload.Type<?> type) {
        return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(listener, type.id());
    }
    
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        player.connection.send(createS2CPacket(payload));
    }
    
    public static Packet<ClientGamePacketListener> createS2CPacket(CustomPacketPayload payload) {
        return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.createS2CPacket(
            payload.type().id(),
            PayloadTypeRegistry.encode(PayloadTypeRegistry.playS2C(), payload)
        );
    }
}
