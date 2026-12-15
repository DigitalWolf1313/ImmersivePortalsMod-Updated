package qouteall.q_misc_util.platform.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

public final class ClientCommands {
    public static LiteralArgumentBuilder<ClientCommandSource> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }
    
    public static <T> RequiredArgumentBuilder<ClientCommandSource, T> argument(String name, ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }
    
    private ClientCommands() {
    }
}
