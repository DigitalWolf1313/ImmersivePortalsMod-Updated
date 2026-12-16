package qouteall.q_misc_util.platform.net;

import net.minecraft.client.Minecraft;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Fired when the client has joined a world.
 * The handler and sender arguments are not available on every loader and may be null.
 */
public final class ClientPlayConnectionEvents {
    public static final Event<Join> JOIN = EventFactory.createArrayBacked(
        Join.class,
        listeners -> (handler, sender, client) -> {
            for (Join listener : listeners) {
                listener.onPlayReady(handler, sender, client);
            }
        }
    );
    
    @FunctionalInterface
    public interface Join {
        void onPlayReady(Object handler, Object sender, Minecraft client);
    }
    
    private ClientPlayConnectionEvents() {
    }
}
