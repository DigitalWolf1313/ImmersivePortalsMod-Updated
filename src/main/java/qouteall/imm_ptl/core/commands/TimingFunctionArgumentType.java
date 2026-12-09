package qouteall.imm_ptl.core.commands;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.network.chat.Component;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.animation.TimingFunction;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class TimingFunctionArgumentType implements SerializableArgument.ContextFree<TimingFunction> {
    
    public static final TimingFunctionArgumentType instance = new TimingFunctionArgumentType();
    
    public static final SerializableArgument.Type<TimingFunctionArgumentType> TYPE = SerializableArgument.singletonType(instance);
    
    @Override
    public SerializableArgument.Type<TimingFunctionArgumentType> type() {
        return TYPE;
    }
    
    public static final DynamicCommandExceptionType exceptionType =
        new DynamicCommandExceptionType(object ->
            Component.literal("Invalid Timing Function "+object)
        );
    
    public static TimingFunction get(CommandContext<?> context, String argName) {
        return context.getArgument(argName, TimingFunction.class);
    }
    
    @Override
    public TimingFunction parse(StringReader reader) throws CommandSyntaxException {
        String s = reader.readUnquotedString();
        
        // will throw IllegalArgumentException if invalid
        return TimingFunction.valueOf(s);
    }
    
    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(
            Arrays.stream(TimingFunction.values())
                .map(Enum::name)
                .collect(Collectors.toList()),
            builder
        );
    }
    
    @Override
    public Collection<String> getExamples() {
        return Arrays.stream(TimingFunction.values())
            .map(Enum::toString).collect(Collectors.toList());
    }
    
    public static void init() {
        Registry.register(BuiltInRegistries.COMMAND_ARGUMENT_TYPE, McHelper.newResourceLocation("imm_ptl:timing_function_argument_type"), TYPE);
        
    }
}
