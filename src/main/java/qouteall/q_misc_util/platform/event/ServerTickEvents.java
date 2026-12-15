package qouteall.q_misc_util.platform.event;

import net.minecraft.server.MinecraftServer;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Loader independent counterpart of Fabric's ServerTickEvents.
 * Each loader's glue code fires it.
 */
public final class ServerTickEvents {
    public static final Event<EndTick> END_SERVER_TICK = EventFactory.createArrayBacked(
        EndTick.class,
        listeners -> server -> {
            for (EndTick listener : listeners) {
                listener.onEndTick(server);
            }
        }
    );
    
    @FunctionalInterface
    public interface EndTick {
        void onEndTick(MinecraftServer server);
    }
    
    private ServerTickEvents() {
    }
}
