package qouteall.imm_ptl.fabric;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

/**
 * Forwards Fabric's events and networking to the loader independent facades.
 * It runs after the common initialization, so that all payload types and receivers are known.
 */
final class FabricGlue {
    static void init() {
        registerTypes(PayloadTypeRegistry.clientboundPlay(), qouteall.q_misc_util.platform.net.PayloadTypeRegistry.clientboundPlay());
        registerTypes(PayloadTypeRegistry.serverboundPlay(), qouteall.q_misc_util.platform.net.PayloadTypeRegistry.serverboundPlay());
        registerTypes(PayloadTypeRegistry.clientboundConfiguration(), qouteall.q_misc_util.platform.net.PayloadTypeRegistry.clientboundConfiguration());
        registerTypes(PayloadTypeRegistry.serverboundConfiguration(), qouteall.q_misc_util.platform.net.PayloadTypeRegistry.serverboundConfiguration());
        
        qouteall.q_misc_util.platform.net.ServerPlayNetworking.receivers().forEach(FabricGlue::playReceiver);
        qouteall.q_misc_util.platform.net.ServerConfigurationNetworking.receivers().forEach(FabricGlue::configReceiver);
        
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) ->
            qouteall.q_misc_util.platform.net.ServerConfigurationConnectionEvents.CONFIGURE.invoker()
                .onSendConfiguration(handler, server, handler::addTask)
        );
        ServerTickEvents.END_SERVER_TICK.register(server ->
            qouteall.q_misc_util.platform.event.ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server)
        );
        ServerLifecycleEvents.SERVER_STARTED.register(server ->
            qouteall.q_misc_util.platform.event.ServerLifecycleEvents.SERVER_STARTED.invoker().onServerStarted(server)
        );
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) ->
            qouteall.q_misc_util.platform.event.ServerLifecycleEvents.END_DATA_PACK_RELOAD.invoker()
                .endDataPackReload(server, resourceManager, success)
        );
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) ->
            qouteall.q_misc_util.platform.event.CommandRegistrationCallback.EVENT.invoker()
                .register(dispatcher, buildContext, environment)
        );
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            qouteall.q_misc_util.platform.event.AttackBlockCallback.EVENT.invoker()
                .interact(player, world, hand, pos, direction)
        );
    }
    
    private static <B extends FriendlyByteBuf> void registerTypes(
        PayloadTypeRegistry<B> target, qouteall.q_misc_util.platform.net.PayloadTypeRegistry<B> source
    ) {
        for (var entry : source.entries()) {
            registerType(target, entry);
        }
    }
    
    private static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerType(
        PayloadTypeRegistry<B> target, qouteall.q_misc_util.platform.net.PayloadTypeRegistry.Entry<B, T> entry
    ) {
        target.register(entry.type(), entry.codec());
    }
    
    private static <T extends CustomPacketPayload> void playReceiver(
        qouteall.q_misc_util.platform.net.ServerPlayNetworking.Receiver<T> receiver
    ) {
        ServerPlayNetworking.registerGlobalReceiver(receiver.type(), (payload, context) -> {
            ServerPlayer player = context.player();
            receiver.handler().receive(payload, () -> player);
        });
    }
    
    private static <T extends CustomPacketPayload> void configReceiver(
        qouteall.q_misc_util.platform.net.ServerConfigurationNetworking.Receiver<T> receiver
    ) {
        ServerConfigurationNetworking.registerGlobalReceiver(receiver.type(), (payload, context) -> {
            ServerConfigurationPacketListenerImpl listener = context.packetListener();
            receiver.handler().receive(payload, new qouteall.q_misc_util.platform.net.ServerConfigurationNetworking.Context() {
                @Override
                public ServerConfigurationPacketListenerImpl packetListener() {
                    return listener;
                }
                
                @Override
                public void completeTask(ConfigurationTask.Type type) {
                    listener.completeTask(type);
                }
            });
        });
    }
}
