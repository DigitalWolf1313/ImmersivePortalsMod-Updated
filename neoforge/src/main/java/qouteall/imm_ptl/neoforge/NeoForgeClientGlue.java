package qouteall.imm_ptl.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import qouteall.imm_ptl.core.platform_specific.IPConfigGUI;
import qouteall.imm_ptl.core.platform_specific.IPModEntryClient;
import qouteall.imm_ptl.core.wiki.WikiClient;
import qouteall.imm_ptl.peripheral.PeripheralModMain;
import qouteall.imm_ptl.peripheral.wand.PortalWandKeys;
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
    
    /**
     * The source type of a context cannot be changed with a typed call, so the copy is raw.
     * The shared providers only read the shared source.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static CompletableFuture<Suggestions> suggest(
        SuggestionProvider<ClientCommandSource> provider, CommandContext<?> context, SuggestionsBuilder builder
    ) throws CommandSyntaxException {
        return provider.getSuggestions(((CommandContext) context).copyFor(ClientCommandSource.INSTANCE), builder);
    }
    
    static void initClient() {
        // The block render layers are registered in the client setup event instead.
        PeripheralModMain.initClient();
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
                
                // The shader loading hooks are connected by client init, after the first shader load.
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.gameRenderer.reloadShaders(minecraft.getResourceManager());
            }
        });
        
        // NeoForge only accepts render layers while the client is loading.
        modBus.addListener((FMLClientSetupEvent event) ->
            event.enqueueWork(PeripheralModEntryClient::registerBlockRenderLayers)
        );
        
        container.registerExtensionPoint(
            IConfigScreenFactory.class,
            (IConfigScreenFactory) (c, parent) -> IPConfigGUI.createClothConfigScreen(parent)
        );
        
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            PlatformClientImpl.rendererEvent = event;
            try {
                IPModEntryClient.initPortalRenderers();
            }
            finally {
                PlatformClientImpl.rendererEvent = null;
            }
        });
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            // NeoForge reads the saved key bindings right after this event, which is before client init runs.
            // The keys are therefore created here.
            PortalWandKeys.init();
            WikiClient.registerKey();
            PlatformClientImpl.KEY_MAPPINGS.forEach(event::register);
        });
        
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) ->
            ClientTickEvents.START_CLIENT_TICK.invoker().onStartTick(Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
            ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick(Minecraft.getInstance())
        );
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) ->
            ScreenEvents.fireAfterRender(
                event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick()
            )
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
                provider -> (context, builder) -> suggest(provider, context, builder)
            );
        });
    }
    }
