package qouteall.q_misc_util.platform.net;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import qouteall.q_misc_util.platform.Platform;

import java.util.ArrayList;
import java.util.List;

/**
 * Loader independent counterpart of Fabric's ServerConfigurationNetworking.
 */
public final class ServerConfigurationNetworking {
    public interface Context {
        ServerConfigurationPacketListenerImpl packetListener();
        
        void completeTask(ConfigurationTask.Type type);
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
    
    public static boolean canSend(ServerConfigurationPacketListenerImpl handler, CustomPacketPayload.Type<?> type) {
        return Platform.get().canSendConfigurationPayload(handler, type);
    }
    
    public static Packet<ClientCommonPacketListener> createClientboundPacket(CustomPacketPayload payload) {
        return new ClientboundCustomPayloadPacket(payload);
    }
    
    private ServerConfigurationNetworking() {
    }
}
