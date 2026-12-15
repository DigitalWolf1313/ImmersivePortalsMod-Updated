package qouteall.q_misc_util.platform.net;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

import java.util.function.Consumer;

/**
 * Loader independent counterpart of Fabric's ServerConfigurationConnectionEvents.
 * The listener adds its configuration tasks through the consumer argument.
 */
public final class ServerConfigurationConnectionEvents {
    public static final Event<Configure> CONFIGURE = EventFactory.createArrayBacked(
        Configure.class,
        listeners -> (handler, server, addTask) -> {
            for (Configure listener : listeners) {
                listener.onSendConfiguration(handler, server, addTask);
            }
        }
    );
    
    @FunctionalInterface
    public interface Configure {
        void onSendConfiguration(
            ServerConfigurationPacketListenerImpl handler,
            MinecraftServer server,
            Consumer<ConfigurationTask> addTask
        );
    }
    
    private ServerConfigurationConnectionEvents() {
    }
}
