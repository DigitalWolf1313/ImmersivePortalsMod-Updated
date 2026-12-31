package qouteall.imm_ptl.fabric;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import qouteall.q_misc_util.platform.command.ClientCommandBridge;
import qouteall.q_misc_util.platform.command.ClientCommandSource;

final class FabricClientGlue {
    static void init() {
        qouteall.q_misc_util.platform.net.ClientPlayNetworking.receivers().forEach(FabricClientGlue::playReceiver);
        qouteall.q_misc_util.platform.net.ClientConfigurationNetworking.receivers().forEach(FabricClientGlue::configReceiver);
        
        ClientTickEvents.START_CLIENT_TICK.register(client ->
            qouteall.q_misc_util.platform.event.ClientTickEvents.START_CLIENT_TICK.invoker().onStartTick(client)
        );
        ClientTickEvents.END_CLIENT_TICK.register(client ->
            qouteall.q_misc_util.platform.event.ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick(client)
        );
        ClientLoginConnectionEvents.INIT.register((handler, client) ->
            qouteall.q_misc_util.platform.net.ClientLoginConnectionEvents.INIT.invoker().onLoginStart(handler, client)
        );
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
            qouteall.q_misc_util.platform.net.ClientPlayConnectionEvents.JOIN.invoker().onPlayReady(handler, sender, client)
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            qouteall.q_misc_util.platform.net.ClientPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(handler, client)
        );
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) ->
                qouteall.q_misc_util.platform.event.ScreenEvents.fireAfterExtract(s, graphics, mouseX, mouseY, delta)
            )
        );
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            CommandDispatcher<ClientCommandSource> shared = new CommandDispatcher<>();
            qouteall.q_misc_util.platform.event.ClientCommandRegistrationCallback.EVENT.invoker()
                .register(shared, buildContext);
            ClientCommandBridge.bridge(shared, dispatcher, source -> ClientCommandSource.INSTANCE);
        });
    }
    
    private static <T extends CustomPacketPayload> void playReceiver(
        qouteall.q_misc_util.platform.net.ClientPlayNetworking.Receiver<T> receiver
    ) {
        ClientPlayNetworking.registerGlobalReceiver(receiver.type(), (payload, context) ->
            receiver.handler().receive(payload, Minecraft::getInstance)
        );
    }
    
    private static <T extends CustomPacketPayload> void configReceiver(
        qouteall.q_misc_util.platform.net.ClientConfigurationNetworking.Receiver<T> receiver
    ) {
        ClientConfigurationNetworking.registerGlobalReceiver(receiver.type(), (payload, context) ->
            receiver.handler().receive(payload, () -> context.responseSender()::sendPacket)
        );
    }
}
