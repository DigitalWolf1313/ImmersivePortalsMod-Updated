package qouteall.imm_ptl.neoforge;

import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;
import qouteall.imm_ptl.core.platform_specific.IPConfigGUI;
import qouteall.imm_ptl.core.platform_specific.IPModEntryClient;
import qouteall.imm_ptl.peripheral.platform_specific.PeripheralModEntryClient;
import qouteall.q_misc_util.MiscUtilModEntryClient;
import qouteall.q_misc_util.platform.PlatformClientImpl;
import qouteall.q_misc_util.platform.command.ClientCommandBridge;
import qouteall.q_misc_util.platform.command.ClientCommandSource;
import qouteall.q_misc_util.platform.event.ClientCommandRegistrationCallback;
import qouteall.q_misc_util.platform.event.ClientTickEvents;
import qouteall.q_misc_util.platform.event.ScreenEvents;
import qouteall.q_misc_util.platform.net.ClientLoginConnectionEvents;
import qouteall.q_misc_util.platform.net.ClientPlayConnectionEvents;

final class NeoForgeClientGlue {
    private static boolean clientInitialized = false;
    
    static void initClient() {
        PeripheralModEntryClient.initClient();
        IPModEntryClient.initClient();
        MiscUtilModEntryClient.initClient();
    }
    
    static void register(IEventBus modBus, ModContainer container) {
        // The Minecraft instance does not exist during mod loading, including the client setup event.
        // Client classes cache it in static fields, so client init waits for the first client tick.
        // The listener has the highest priority so that init finishes before other tick listeners run.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientTickEvent.Pre event) -> {
            if (!clientInitialized) {
                clientInitialized = true;
                initClient();
            }
        });
        
        container.registerExtensionPoint(
            IConfigScreenFactory.class,
            (IConfigScreenFactory) (c, parent) -> IPConfigGUI.createClothConfigScreen(parent)
        );
        
        // Entity renderers live in a client registry that has its own registry event.
        modBus.addListener((RegisterEvent event) -> {
            if (event.getRegistryKey().equals(ClientRegistries.ENTITY_RENDERER)) {
                IPModEntryClient.initPortalRenderers();
            }
        });
        modBus.addListener((RegisterKeyMappingsEvent event) ->
            PlatformClientImpl.KEY_MAPPINGS.forEach(event::register)
        );
        
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) ->
            ClientTickEvents.START_CLIENT_TICK.invoker().onStartTick(Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
            ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick(Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) ->
            ScreenEvents.fireAfterExtract(event.getScreen(), event.getGuiGraphics())
        );
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) ->
            ClientPlayConnectionEvents.JOIN.invoker().onPlayReady(null, null, Minecraft.getInstance())
        );
        
        // There is no event before the configuration phase, so the reset happens at the previous logout.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
            ClientLoginConnectionEvents.INIT.invoker().onLoginStart(null, Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
            ClientPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(null, Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> {
            CommandDispatcher<ClientCommandSource> shared = new CommandDispatcher<>();
            ClientCommandRegistrationCallback.EVENT.invoker().register(shared, event.getBuildContext());
            ClientCommandBridge.mirror(
                shared, event.getDispatcher(), source -> ClientCommandSource.INSTANCE,
                provider -> new ClientSuggestion(provider).toBrigadier()
            );
        });
    }
    
    /**
     * NeoForge copies the client command tree into the suggestion tree and requires every custom provider to be a wrapped {@link CustomSuggestion}.
     * The wrapper then runs with a suggestion context instead of the client command source.
     * Providers of the shared client commands are handed a context that has the shared source.
     * The type is never serialized because client commands are not sent to the server.
     */
    private record ClientSuggestion(SuggestionProvider<ClientCommandSource> provider) implements SerializableCustomSuggestion {
        @Override
        public SerializableCustomSuggestion.Type<? extends SerializableCustomSuggestion> type() {
            return SerializableCustomSuggestion.singletonType(this);
        }
        
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public CompletableFuture<Suggestions> generate(
            CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder
        ) throws CommandSyntaxException {
            CommandContext<ClientCommandSource> clientContext = ((CommandContext) context).copyFor(ClientCommandSource.INSTANCE);
            return provider.getSuggestions(clientContext, builder);
        }
    }
}
