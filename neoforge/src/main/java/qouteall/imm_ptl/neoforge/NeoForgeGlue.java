package qouteall.imm_ptl.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import qouteall.q_misc_util.platform.event.AttackBlockCallback;
import qouteall.q_misc_util.platform.event.CommandRegistrationCallback;
import qouteall.q_misc_util.platform.event.ServerLifecycleEvents;
import qouteall.q_misc_util.platform.event.ServerTickEvents;
import qouteall.q_misc_util.platform.net.ClientConfigurationNetworking;
import qouteall.q_misc_util.platform.net.ClientPlayNetworking;
import qouteall.q_misc_util.platform.net.PayloadTypeRegistry;
import qouteall.q_misc_util.platform.net.ServerConfigurationConnectionEvents;
import qouteall.q_misc_util.platform.net.ServerConfigurationNetworking;
import qouteall.q_misc_util.platform.net.ServerPlayNetworking;

/**
 * Forwards NeoForge's events and networking to the loader independent facades.
 */
final class NeoForgeGlue {
    static void register(IEventBus modBus) {
        modBus.addListener(NeoForgeGlue::registerPayloads);
        modBus.addListener((RegisterConfigurationTasksEvent event) ->
            ServerConfigurationConnectionEvents.CONFIGURE.invoker().onSendConfiguration(
                (ServerConfigurationPacketListenerImpl) event.getListener(),
                ServerLifecycleHooks.getCurrentServer(),
                event::register
            )
        );
        
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
            ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(event.getServer())
        );
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
            ServerLifecycleEvents.SERVER_STARTED.invoker().onServerStarted(event.getServer())
        );
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            // A null player means that the data packs were reloaded.
            if (event.getPlayer() == null) {
                var server = event.getPlayerList().getServer();
                ServerLifecycleEvents.END_DATA_PACK_RELOAD.invoker()
                    .endDataPackReload(server, server.getResourceManager(), true);
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
            CommandRegistrationCallback.EVENT.invoker().register(
                event.getDispatcher(), event.getBuildContext(), event.getCommandSelection()
            )
        );
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
                return;
            }
            InteractionResult result = AttackBlockCallback.EVENT.invoker().interact(
                event.getEntity(), event.getLevel(), event.getHand(), event.getPos(), event.getFace()
            );
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
            }
        });
    }
    
    // The registrar is optional so that the mod's own check decides what happens to clients without it.
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        
        for (var entry : PayloadTypeRegistry.clientboundPlay().entries()) {
            playToClient(registrar, entry);
        }
        for (var entry : PayloadTypeRegistry.serverboundPlay().entries()) {
            playToServer(registrar, entry);
        }
        for (var entry : PayloadTypeRegistry.clientboundConfiguration().entries()) {
            configToClient(registrar, entry);
        }
        for (var entry : PayloadTypeRegistry.serverboundConfiguration().entries()) {
            configToServer(registrar, entry);
        }
    }
    
    private static <T extends CustomPacketPayload> void playToClient(
        PayloadRegistrar registrar, PayloadTypeRegistry.Entry<RegistryFriendlyByteBuf, T> entry
    ) {
        registrar.playToClient(entry.type(), entry.codec(), (payload, context) -> {
            var handler = ClientPlayNetworking.handlerFor(entry.type());
            if (handler != null) {
                handler.receive(payload, Minecraft::getInstance);
            }
        });
    }
    
    private static <T extends CustomPacketPayload> void playToServer(
        PayloadRegistrar registrar, PayloadTypeRegistry.Entry<RegistryFriendlyByteBuf, T> entry
    ) {
        registrar.playToServer(entry.type(), entry.codec(), (payload, context) -> {
            var handler = ServerPlayNetworking.handlerFor(entry.type());
            if (handler != null) {
                handler.receive(payload, () -> (ServerPlayer) context.player());
            }
        });
    }
    
    private static <T extends CustomPacketPayload> void configToClient(
        PayloadRegistrar registrar, PayloadTypeRegistry.Entry<FriendlyByteBuf, T> entry
    ) {
        registrar.configurationToClient(entry.type(), entry.codec(), (payload, context) -> {
            var handler = ClientConfigurationNetworking.handlerFor(entry.type());
            if (handler != null) {
                handler.receive(payload, () -> context::reply);
            }
        });
    }
    
    private static <T extends CustomPacketPayload> void configToServer(
        PayloadRegistrar registrar, PayloadTypeRegistry.Entry<FriendlyByteBuf, T> entry
    ) {
        registrar.configurationToServer(entry.type(), entry.codec(), (payload, context) -> {
            var handler = ServerConfigurationNetworking.handlerFor(entry.type());
            if (handler != null) {
                handler.receive(payload, configContext(context));
            }
        });
    }
    
    private static ServerConfigurationNetworking.Context configContext(IPayloadContext context) {
        return new ServerConfigurationNetworking.Context() {
            @Override
            public ServerConfigurationPacketListenerImpl packetListener() {
                return (ServerConfigurationPacketListenerImpl) context.listener();
            }
            
            @Override
            public void completeTask(ConfigurationTask.Type type) {
                context.finishCurrentTask(type);
            }
        };
    }
}
