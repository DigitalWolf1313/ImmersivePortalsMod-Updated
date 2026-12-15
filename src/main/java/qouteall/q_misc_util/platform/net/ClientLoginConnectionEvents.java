package qouteall.q_misc_util.platform.net;

import net.minecraft.client.Minecraft;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Fired when the client starts to connect.
 * The handler argument is not available on every loader and may be null.
 */
public final class ClientLoginConnectionEvents {
    public static final Event<Init> INIT = EventFactory.createArrayBacked(
        Init.class,
        listeners -> (handler, client) -> {
            for (Init listener : listeners) {
                listener.onLoginStart(handler, client);
            }
        }
    );
    
    @FunctionalInterface
    public interface Init {
        void onLoginStart(Object handler, Minecraft client);
    }
    
    private ClientLoginConnectionEvents() {
    }
}
