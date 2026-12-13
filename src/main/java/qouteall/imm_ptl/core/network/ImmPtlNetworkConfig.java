package qouteall.imm_ptl.core.network;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.q_misc_util.backport.network.ClientPlayNetworking;
import qouteall.q_misc_util.backport.network.CustomPacketPayload;
import qouteall.q_misc_util.backport.network.PayloadTypeRegistry;
import qouteall.q_misc_util.backport.network.ServerPlayNetworking;
import qouteall.q_misc_util.backport.network.StreamCodec;

/**
 * The version handshake runs right after joining, because 1.20.1 has no configuration phase.
 */
public class ImmPtlNetworkConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    // The server may take a while to send its version after the client joins.
    private static final int SERVER_VERSION_WAIT_TICKS = 200;
    
    public static record ModVersion(
        int major, int minor, int patch
    ) {
        // for dev env
        public static final ModVersion OTHER = new ModVersion(0, 0, 0);
        
        public static ModVersion read(FriendlyByteBuf buf) {
            int major = buf.readVarInt();
            int minor = buf.readVarInt();
            int patch = buf.readVarInt();
            return new ModVersion(major, minor, patch);
        }
        
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(major);
            buf.writeVarInt(minor);
            buf.writeVarInt(patch);
        }
        
        @Override
        public String toString() {
            return "%d.%d.%d".formatted(major, minor, patch);
        }
        
        public boolean isNormalVersion() {
            return !OTHER.equals(this);
        }
        
        public boolean isCompatibleWith(ModVersion another) {
            return major == another.major && minor == another.minor;
        }
    }
    
    public static ModVersion immPtlVersion;
    
    public static record S2CConfigStartPacket(
        ModVersion versionFromServer
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<S2CConfigStartPacket> TYPE =
            new CustomPacketPayload.Type<>(
                McHelper.newResourceLocation("iportal:config_packet")
            );
        
        public static final StreamCodec<FriendlyByteBuf, S2CConfigStartPacket> CODEC = StreamCodec.of(
            (b, p) -> p.write(b), S2CConfigStartPacket::read
        );
        
        public static S2CConfigStartPacket read(FriendlyByteBuf buf) {
            ModVersion info = ModVersion.read(buf);
            return new S2CConfigStartPacket(info);
        }
        
        public void write(FriendlyByteBuf buf) {
            versionFromServer.write(buf);
        }
        
        // handled on client side
        @Environment(EnvType.CLIENT)
        public void handle(ClientPlayNetworking.Context context) {
            LOGGER.info(
                "Client received ImmPtl config packet. Server mod version: {}", versionFromServer
            );
            
            serverVersion = versionFromServer;
            waitingForServerVersion = false;
            
            ClientPlayNetworking.send(new C2SConfigCompletePacket(
                immPtlVersion, IPConfig.getConfig().clientTolerantVersionMismatchWithServer
            ));
            
            warnPatchVersionMismatch();
        }
        
        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
    public record C2SConfigCompletePacket(
        ModVersion versionFromClient,
        boolean clientTolerantVersionMismatch
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<C2SConfigCompletePacket> TYPE =
            new CustomPacketPayload.Type<>(
                McHelper.newResourceLocation("iportal:configure_complete")
            );
        public static final StreamCodec<FriendlyByteBuf, C2SConfigCompletePacket> CODEC = StreamCodec.of(
            (b, p) -> p.write(b), C2SConfigCompletePacket::read
        );
        
        public static C2SConfigCompletePacket read(FriendlyByteBuf buf) {
            ModVersion info = ModVersion.read(buf);
            boolean clientTolerantVersionMismatch = buf.readBoolean();
            return new C2SConfigCompletePacket(info, clientTolerantVersionMismatch);
        }
        
        public void write(FriendlyByteBuf buf) {
            versionFromClient.write(buf);
            buf.writeBoolean(clientTolerantVersionMismatch);
        }
        
        // handled on server side
        public void handle(ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            GameProfile gameProfile = player.getGameProfile();
            
            LOGGER.info(
                "Server received ImmPtl config packet. Mod version: {} Player: {} {}",
                versionFromClient, gameProfile.getName(), gameProfile.getId()
            );
            
            if (versionFromClient.isNormalVersion() && immPtlVersion.isNormalVersion()) {
                if ((versionFromClient.major != immPtlVersion.major ||
                    versionFromClient.minor != immPtlVersion.minor) &&
                    !IPConfig.getConfig().serverTolerantVersionMismatchWithClient &&
                    !clientTolerantVersionMismatch
                ) {
                    player.connection.disconnect(Component.translatable(
                        "imm_ptl.mod_major_minor_version_mismatch",
                        immPtlVersion.toString(),
                        versionFromClient.toString()
                    ));
                    LOGGER.info(
                        """
                            Disconnecting client because of ImmPtl version difference (only patch version difference is tolerated).
                            Game Profile: {}
                            Client ImmPtl version: {}
                            Server ImmPtl version: {}""",
                        gameProfile, versionFromClient, immPtlVersion
                    );
                }
            }
        }
        
        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
    public static void init() {
        immPtlVersion = O_O.getImmPtlVersion();
        
        LOGGER.info("Immersive Portals Core version {}", immPtlVersion);
        
        PayloadTypeRegistry.playS2C().register(
            S2CConfigStartPacket.TYPE, S2CConfigStartPacket.CODEC
        );
        
        PayloadTypeRegistry.playC2S().register(
            C2SConfigCompletePacket.TYPE, C2SConfigCompletePacket.CODEC
        );
        
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            
            if (ServerPlayNetworking.canSend(handler, S2CConfigStartPacket.TYPE)) {
                ServerPlayNetworking.send(player, new S2CConfigStartPacket(immPtlVersion));
            }
            else {
                if (server.isDedicatedServer()) {
                    if (IPConfig.getConfig().serverRejectClientWithoutImmPtl) {
                        // cannot use translation key here
                        // because the translation does not exist on client without the mod
                        handler.disconnect(Component.literal(
                            """
                                The server detected that client does not install Immersive Portals mod.
                                A server with Immersive Portals mod only works with the clients that have it.
                                
                                (Note: The networking sync may be interfered by Essential mod or other mods. When you are using these mods, the detection may malfunction. In this case, you can disable networking check in the server side by changing `serverRejectClientWithoutImmPtl` to `false` in the server's config file `config/immersive_portals.json` and restart.)
                                """
                        ));
                    }
                    else {
                        GameProfile gameProfile = player.getGameProfile();
                        
                        LOGGER.warn(
                            "Fabric API's sendable channel sync detected that client does not install ImmPtl. {} {}",
                            gameProfile.getName(), gameProfile.getId()
                        );
                    }
                }
                else {
                    LOGGER.error("ImmPtl configuration channel is non-sendable from Fabric API in integrated server. Fabric API sendable channel sync is interfered.");
                }
            }
        });
        
        ServerPlayNetworking.registerGlobalReceiver(
            C2SConfigCompletePacket.TYPE,
            C2SConfigCompletePacket::handle
        );
    }
    
    @Environment(EnvType.CLIENT)
    public static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(
            S2CConfigStartPacket.TYPE,
            S2CConfigStartPacket::handle
        );
        
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            // It becomes not null when receiving the ImmPtl config packet.
            serverVersion = null;
            waitingForServerVersion = true;
            waitedTicks = 0;
        });
        
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            waitingForServerVersion = false;
        });
        
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!waitingForServerVersion) {
                return;
            }
            
            waitedTicks++;
            if (waitedTicks > SERVER_VERSION_WAIT_TICKS) {
                waitingForServerVersion = false;
                if (serverVersion == null) {
                    warnServerMissingImmPtl();
                }
            }
        });
    }
    
    private static void warnPatchVersionMismatch() {
        if (serverVersion != null &&
            serverVersion.isNormalVersion() &&
            immPtlVersion.isNormalVersion() &&
            !serverVersion.equals(immPtlVersion)
        ) {
            if (IPConfig.getConfig().shouldDisplayWarning("mod_version_mismatch")) {
                MutableComponent text =
                    Component.translatable(
                        "imm_ptl.mod_patch_version_mismatch",
                        Component.literal(serverVersion.toString())
                            .withStyle(ChatFormatting.GOLD),
                        Component.literal(immPtlVersion.toString())
                            .withStyle(ChatFormatting.GOLD)
                    ).append(
                        IPMcHelper.getDisableWarningText("mod_version_mismatch")
                    );
                CHelper.printChat(text);
            }
        }
    }
    
    // used on client
    private static @Nullable ImmPtlNetworkConfig.ModVersion serverVersion = null;
    private static boolean waitingForServerVersion = false;
    private static int waitedTicks = 0;
    
    // should be called from client
    public static boolean doesServerHaveImmPtl() {
        return serverVersion != null;
    }
    
    private static void warnServerMissingImmPtl() {
        Minecraft.getInstance().execute(() -> {
            CHelper.printChat(Component.translatable("imm_ptl.server_missing_immptl"));
        });
    }
}
