package qouteall.q_misc_util.platform.event;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import qouteall.dimlib.api.event.Event;
import qouteall.dimlib.api.event.EventFactory;

/**
 * Loader independent counterpart of Fabric's CommandRegistrationCallback.
 */
@FunctionalInterface
public interface CommandRegistrationCallback {
    Event<CommandRegistrationCallback> EVENT = EventFactory.createArrayBacked(
        CommandRegistrationCallback.class,
        listeners -> (dispatcher, buildContext, environment) -> {
            for (CommandRegistrationCallback listener : listeners) {
                listener.register(dispatcher, buildContext, environment);
            }
        }
    );
    
    void register(
        CommandDispatcher<CommandSourceStack> dispatcher,
        CommandBuildContext buildContext,
        Commands.CommandSelection environment
    );
}
