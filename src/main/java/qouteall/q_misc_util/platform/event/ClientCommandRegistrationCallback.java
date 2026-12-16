package qouteall.q_misc_util.platform.event;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;
import qouteall.q_misc_util.platform.command.ClientCommandSource;

/**
 * The commands registered here are bridged into the loader's client command dispatcher.
 * See {@link qouteall.q_misc_util.platform.command.ClientCommandBridge}.
 */
@FunctionalInterface
public interface ClientCommandRegistrationCallback {
    Event<ClientCommandRegistrationCallback> EVENT = EventFactory.createArrayBacked(
        ClientCommandRegistrationCallback.class,
        listeners -> (dispatcher, buildContext) -> {
            for (ClientCommandRegistrationCallback listener : listeners) {
                listener.register(dispatcher, buildContext);
            }
        }
    );
    
    void register(CommandDispatcher<ClientCommandSource> dispatcher, CommandBuildContext buildContext);
}
