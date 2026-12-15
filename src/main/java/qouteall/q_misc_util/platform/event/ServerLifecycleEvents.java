package qouteall.q_misc_util.platform.event;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Loader independent counterpart of Fabric's ServerLifecycleEvents.
 * END_DATA_PACK_RELOAD is not fired by the loaders at the first data pack load of a server.
 * SERVER_STARTED covers that case.
 */
public final class ServerLifecycleEvents {
    public static final Event<ServerStarted> SERVER_STARTED = EventFactory.createArrayBacked(
        ServerStarted.class,
        listeners -> server -> {
            for (ServerStarted listener : listeners) {
                listener.onServerStarted(server);
            }
        }
    );
    
    public static final Event<EndDataPackReload> END_DATA_PACK_RELOAD = EventFactory.createArrayBacked(
        EndDataPackReload.class,
        listeners -> (server, resourceManager, success) -> {
            for (EndDataPackReload listener : listeners) {
                listener.endDataPackReload(server, resourceManager, success);
            }
        }
    );
    
    @FunctionalInterface
    public interface ServerStarted {
        void onServerStarted(MinecraftServer server);
    }
    
    @FunctionalInterface
    public interface EndDataPackReload {
        void endDataPackReload(MinecraftServer server, ResourceManager resourceManager, boolean success);
    }
    
    private ServerLifecycleEvents() {
    }
}
