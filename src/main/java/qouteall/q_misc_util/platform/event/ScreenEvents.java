package qouteall.q_misc_util.platform.event;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Loader independent counterpart of the per-screen events of Fabric's ScreenEvents.
 * The loader's glue code calls {@link #fireAfterRender} for every screen it renders.
 */
public final class ScreenEvents {
    private static final Map<Screen, Event<AfterRender>> EVENTS = new WeakHashMap<>();
    
    public static synchronized Event<AfterRender> afterRender(Screen screen) {
        return EVENTS.computeIfAbsent(screen, s -> EventFactory.createArrayBacked(
            AfterRender.class,
            listeners -> (s1, graphics, mouseX, mouseY, delta) -> {
                for (AfterRender listener : listeners) {
                    listener.afterRender(s1, graphics, mouseX, mouseY, delta);
                }
            }
        ));
    }
    
    public static void fireAfterRender(
        Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float delta
    ) {
        Event<AfterRender> event;
        synchronized (ScreenEvents.class) {
            event = EVENTS.get(screen);
        }
        if (event != null) {
            event.invoker().afterRender(screen, graphics, mouseX, mouseY, delta);
        }
    }
    
    @FunctionalInterface
    public interface AfterRender {
        void afterRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float delta);
    }
    
    private ScreenEvents() {
    }
}
