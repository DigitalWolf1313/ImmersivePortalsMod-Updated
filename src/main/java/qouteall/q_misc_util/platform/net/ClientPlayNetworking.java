package qouteall.q_misc_util.platform.net;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Loader independent counterpart of Fabric's ClientPlayNetworking.
 */
public final class ClientPlayNetworking {
    @FunctionalInterface
    public interface Context {
        Minecraft client();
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
    
    public static Packet<ServerCommonPacketListener> createServerboundPacket(CustomPacketPayload payload) {
        return new ServerboundCustomPayloadPacket(payload);
    }
    
    private ClientPlayNetworking() {
    }
}
