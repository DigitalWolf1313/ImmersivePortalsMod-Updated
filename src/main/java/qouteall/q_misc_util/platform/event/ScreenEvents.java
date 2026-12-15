package qouteall.q_misc_util.platform.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Loader independent counterpart of the per-screen events of Fabric's ScreenEvents.
 * The loader's glue code calls {@link #fireAfterExtract} for every screen it renders.
 */
public final class ScreenEvents {
    private static final Map<Screen, Event<AfterExtract>> EVENTS = new WeakHashMap<>();
    
    public static synchronized Event<AfterExtract> afterExtract(Screen screen) {
        return EVENTS.computeIfAbsent(screen, s -> EventFactory.createArrayBacked(
            AfterExtract.class,
            listeners -> (s1, graphics, mouseX, mouseY, delta) -> {
                for (AfterExtract listener : listeners) {
                    listener.afterExtract(s1, graphics, mouseX, mouseY, delta);
                }
            }
        ));
    }
    
    public static void fireAfterExtract(
        Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta
    ) {
        Event<AfterExtract> event;
        synchronized (ScreenEvents.class) {
            event = EVENTS.get(screen);
        }
        if (event != null) {
            event.invoker().afterExtract(screen, graphics, mouseX, mouseY, delta);
        }
    }
    
    @FunctionalInterface
    public interface AfterExtract {
        void afterExtract(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
    }
    
    private ScreenEvents() {
    }
}
