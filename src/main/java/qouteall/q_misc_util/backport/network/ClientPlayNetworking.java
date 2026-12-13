package qouteall.q_misc_util.backport.network;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerGamePacketListener;

/**
 * Handlers are always invoked on the client thread.
 */
@Environment(EnvType.CLIENT)
public final class ClientPlayNetworking {
    @FunctionalInterface
    public interface PlayPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }
    
    public record Context(Minecraft client, PacketSender responseSender) {
        public LocalPlayer player() {
            return client.player;
        }
    }
    
    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(
        CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler
    ) {
        return net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
            type.id(),
            (client, listener, buf, sender) -> {
                T payload = PayloadTypeRegistry.<T>decode(PayloadTypeRegistry.playS2C(), type.id(), buf);
                client.execute(() -> handler.receive(payload, new Context(client, sender)));
            }
        );
    }
    
    public static boolean canSend(CustomPacketPayload.Type<?> type) {
        return net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(type.id());
    }
    
    public static void send(CustomPacketPayload payload) {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
            payload.type().id(),
            PayloadTypeRegistry.encode(PayloadTypeRegistry.playC2S(), payload)
        );
    }
    
    public static Packet<ServerGamePacketListener> createC2SPacket(CustomPacketPayload payload) {
        return net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.createC2SPacket(
            payload.type().id(),
            PayloadTypeRegistry.encode(PayloadTypeRegistry.playC2S(), payload)
        );
    }
}
