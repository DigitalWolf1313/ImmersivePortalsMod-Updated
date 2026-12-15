package qouteall.q_misc_util.platform.net;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Loader independent counterpart of Fabric's ServerPlayNetworking.
 * The receivers are collected and registered by the loader's glue code.
 */
public final class ServerPlayNetworking {
    @FunctionalInterface
    public interface Context {
        ServerPlayer player();
    }
    
    @FunctionalInterface
    public interface PlayPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }
    
    public record Receiver<T extends CustomPacketPayload>(
        CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler
    ) {}
    
    private static final List<Receiver<?>> RECEIVERS = new ArrayList<>();
    
    public static <T extends CustomPacketPayload> void registerGlobalReceiver(
        CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler
    ) {
        RECEIVERS.add(new Receiver<>(type, handler));
    }
    
    public static List<Receiver<?>> receivers() {
        return RECEIVERS;
    }
    
    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> PlayPayloadHandler<T> handlerFor(CustomPacketPayload.Type<T> type) {
        for (Receiver<?> receiver : RECEIVERS) {
            if (receiver.type().id().equals(type.id())) {
                return (PlayPayloadHandler<T>) receiver.handler();
            }
        }
        return null;
    }
    
    public static Packet<ClientCommonPacketListener> createClientboundPacket(CustomPacketPayload payload) {
        return new ClientboundCustomPayloadPacket(payload);
    }
    
    private ServerPlayNetworking() {
    }
}
