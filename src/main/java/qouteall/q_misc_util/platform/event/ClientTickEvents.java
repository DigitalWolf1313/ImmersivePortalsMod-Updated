package qouteall.q_misc_util.platform.event;

import net.minecraft.client.Minecraft;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Loader independent counterpart of Fabric's ClientTickEvents.
 */
public final class ClientTickEvents {
    public static final Event<StartTick> START_CLIENT_TICK = EventFactory.createArrayBacked(
        StartTick.class,
        listeners -> client -> {
            for (StartTick listener : listeners) {
                listener.onStartTick(client);
            }
        }
    );
    
    public static final Event<EndTick> END_CLIENT_TICK = EventFactory.createArrayBacked(
        EndTick.class,
        listeners -> client -> {
            for (EndTick listener : listeners) {
                listener.onEndTick(client);
            }
        }
    );
    
    @FunctionalInterface
    public interface StartTick {
        void onStartTick(Minecraft client);
    }
    
    @FunctionalInterface
    public interface EndTick {
        void onEndTick(Minecraft client);
    }
    
    private ClientTickEvents() {
    }
}
