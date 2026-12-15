package qouteall.q_misc_util.platform.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Exposes the commands of a shared dispatcher in a loader's client command dispatcher.
 * Each root literal is registered in the loader's dispatcher with one greedy argument.
 * The text is parsed and executed again by the shared dispatcher.
 * The loader's dispatcher therefore only shows the root literals in its own suggestions.
 *
 * Some loaders cannot accept plain Brigadier suggestion providers.
 * Minecraft 26.4 on NeoForge unwraps every provider into a {@code CustomSuggestion} and throws otherwise.
 * Those loaders should pass {@code withSuggestions = false}, which leaves the argument without suggestions.
 */
public final class ClientCommandBridge {
    public static <S> void bridge(
        CommandDispatcher<ClientCommandSource> shared,
        CommandDispatcher<S> target,
        Function<S, ClientCommandSource> sourceMapper
    ) {
        bridge(shared, target, sourceMapper, true);
    }
    
    public static <S> void bridge(
        CommandDispatcher<ClientCommandSource> shared,
        CommandDispatcher<S> target,
        Function<S, ClientCommandSource> sourceMapper,
        boolean withSuggestions
    ) {
        for (CommandNode<ClientCommandSource> node : shared.getRoot().getChildren()) {
            String name = node.getName();
            
            RequiredArgumentBuilder<S, String> argsNode =
                RequiredArgumentBuilder.<S, String>argument("args", StringArgumentType.greedyString())
                    .executes(context -> run(
                        shared, name, StringArgumentType.getString(context, "args"),
                        sourceMapper.apply(context.getSource())
                    ));
            
            if (withSuggestions) {
                argsNode.suggests((context, builder) -> suggest(shared, name, context, builder, sourceMapper));
            }
            
            target.register(
                LiteralArgumentBuilder.<S>literal(name)
                    .executes(context -> shared.execute(name, sourceMapper.apply(context.getSource())))
                    .then(argsNode)
            );
        }
    }
    
    /**
     * Copies the whole tree of the shared dispatcher into the target dispatcher.
     * Literals and argument types are kept, so the loader derives the suggestions from them.
     * Redirects are not supported.
     * Every executable node runs the full input again in the shared dispatcher.
     *
     * @param suggestionMapper converts the custom suggestion providers of argument nodes.
     */
    public static <S> void mirror(
        CommandDispatcher<ClientCommandSource> shared,
        CommandDispatcher<S> target,
        Function<S, ClientCommandSource> sourceMapper,
        Function<SuggestionProvider<ClientCommandSource>, SuggestionProvider<S>> suggestionMapper
    ) {
        for (CommandNode<ClientCommandSource> node : shared.getRoot().getChildren()) {
            target.getRoot().addChild(mirrorNode(shared, node, sourceMapper, suggestionMapper));
        }
    }
    
    private static <S> CommandNode<S> mirrorNode(
        CommandDispatcher<ClientCommandSource> shared,
        CommandNode<ClientCommandSource> node,
        Function<S, ClientCommandSource> sourceMapper,
        Function<SuggestionProvider<ClientCommandSource>, SuggestionProvider<S>> suggestionMapper
    ) {
        if (node.getRedirect() != null) {
            throw new IllegalStateException("Redirects are not supported in client commands: " + node.getName());
        }
        
        ArgumentBuilder<S, ?> builder;
        if (node instanceof ArgumentCommandNode<ClientCommandSource, ?> argument) {
            builder = mirrorArgument(argument, suggestionMapper);
        }
        else if (node instanceof LiteralCommandNode<ClientCommandSource> literal) {
            builder = LiteralArgumentBuilder.<S>literal(literal.getLiteral());
        }
        else {
            throw new IllegalStateException("Unsupported client command node: " + node);
        }
        
        if (node.getCommand() != null) {
            builder.executes(context -> {
                String input = context.getInput();
                if (input.startsWith("/")) {
                    input = input.substring(1);
                }
                return shared.execute(input, sourceMapper.apply(context.getSource()));
            });
        }
        
        CommandNode<S> result = builder.build();
        for (CommandNode<ClientCommandSource> child : node.getChildren()) {
            result.addChild(mirrorNode(shared, child, sourceMapper, suggestionMapper));
        }
        return result;
    }
    
    private static <S, T> RequiredArgumentBuilder<S, T> mirrorArgument(
        ArgumentCommandNode<ClientCommandSource, T> argument,
        Function<SuggestionProvider<ClientCommandSource>, SuggestionProvider<S>> suggestionMapper
    ) {
        RequiredArgumentBuilder<S, T> builder = RequiredArgumentBuilder.argument(argument.getName(), argument.getType());
        if (argument.getCustomSuggestions() != null) {
            builder.suggests(suggestionMapper.apply(argument.getCustomSuggestions()));
        }
        return builder;
    }
    
    private static int run(
        CommandDispatcher<ClientCommandSource> shared, String name, String args, ClientCommandSource source
    ) throws CommandSyntaxException {
        return shared.execute(name + " " + args, source);
    }
    
    private static <S> CompletableFuture<Suggestions> suggest(
        CommandDispatcher<ClientCommandSource> shared,
        String name,
        CommandContext<S> context,
        SuggestionsBuilder builder,
        Function<S, ClientCommandSource> sourceMapper
    ) {
        String input = name + " " + builder.getRemaining();
        ParseResults<ClientCommandSource> parse = shared.parse(input, sourceMapper.apply(context.getSource()));
        
        // The shared input starts earlier than the loader's remaining text, so the ranges are shifted.
        int shift = builder.getStart() - (name.length() + 1);
        
        return shared.getCompletionSuggestions(parse, input.length()).thenApply(suggestions -> {
            List<Suggestions> parts = new ArrayList<>();
            for (Suggestion suggestion : suggestions.getList()) {
                int start = suggestion.getRange().getStart() + shift;
                parts.add(builder.createOffset(start).suggest(suggestion.getText()).build());
            }
            return Suggestions.merge(builder.getInput(), parts);
        });
    }
    
    private ClientCommandBridge() {
    }
}
