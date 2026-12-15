package qouteall.q_misc_util.platform.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Loader independent counterpart of Fabric's ClientConfigurationNetworking.
 */
public final class ClientConfigurationNetworking {
    @FunctionalInterface
    public interface PacketSender {
        void sendPacket(CustomPacketPayload payload);
    }
    
    @FunctionalInterface
    public interface Context {
        PacketSender responseSender();
    }
    
    @FunctionalInterface
    public interface ConfigurationPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }
    
    public record Receiver<T extends CustomPacketPayload>(
        CustomPacketPayload.Type<T> type, ConfigurationPayloadHandler<T> handler
    ) {}
    
    private static final List<Receiver<?>> RECEIVERS = new ArrayList<>();
    
    public static <T extends CustomPacketPayload> void registerGlobalReceiver(
        CustomPacketPayload.Type<T> type, ConfigurationPayloadHandler<T> handler
    ) {
        RECEIVERS.add(new Receiver<>(type, handler));
    }
    
    public static List<Receiver<?>> receivers() {
        return RECEIVERS;
    }
    
    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> ConfigurationPayloadHandler<T> handlerFor(
        CustomPacketPayload.Type<T> type
    ) {
        for (Receiver<?> receiver : RECEIVERS) {
            if (receiver.type().id().equals(type.id())) {
                return (ConfigurationPayloadHandler<T>) receiver.handler();
            }
        }
        return null;
    }
    
    private ClientConfigurationNetworking() {
    }
}
