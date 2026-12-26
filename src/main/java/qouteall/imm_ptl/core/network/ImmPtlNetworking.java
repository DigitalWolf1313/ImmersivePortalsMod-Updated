package qouteall.imm_ptl.core.network;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import qouteall.imm_ptl.core.portal.global_portals.ClientGlobalPortalStorage;
import qouteall.q_misc_util.platform.net.ClientPlayNetworking;
import qouteall.q_misc_util.platform.net.PayloadTypeRegistry;
import qouteall.q_misc_util.platform.net.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import java.util.UUID;

public class ImmPtlNetworking {
    
    private static final Logger LOGGER = LogUtils.getLogger();
    
    // client to server
    public static record TeleportPacket(
        int dimensionId, Vec3 eyePosBeforeTeleportation, UUID portalId
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<TeleportPacket> TYPE =
            new CustomPacketPayload.Type<>(
                Identifier.fromNamespaceAndPath("imm_ptl", "teleport")
            );
        
        public static final StreamCodec<FriendlyByteBuf, TeleportPacket> CODEC = StreamCodec.of(
            (b, p) -> p.write(b), TeleportPacket::read
        );
        
        public static TeleportPacket read(FriendlyByteBuf buf) {
            int dimId = buf.readVarInt();
            Vec3 pos = new Vec3(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
            );
            UUID portalId = buf.readUUID();
            return new TeleportPacket(dimId, pos, portalId);
        }
        
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(dimensionId);
            buf.writeDouble(eyePosBeforeTeleportation.x);
            buf.writeDouble(eyePosBeforeTeleportation.y);
            buf.writeDouble(eyePosBeforeTeleportation.z);
            buf.writeUUID(portalId);
        }
        
        public void handle(ServerPlayer player) {
            ResourceKey<Level> dim = PortalAPI.serverIntToDimKey(
                player.level().getServer(), dimensionId
            );
            
            ServerTeleportationManager.of(player.level().getServer()).onPlayerTeleportedInClient(
                player, dim, eyePosBeforeTeleportation, portalId
            );
        }
        
        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
    // server to client
    public static record GlobalPortalSyncPacket(
        int dimensionId, CompoundTag data
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<GlobalPortalSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                McHelper.newResourceLocation("imm_ptl:upd_glb_ptl")
            );
        
        public static final StreamCodec<FriendlyByteBuf, GlobalPortalSyncPacket> CODEC = StreamCodec.of(
            (b, p) -> p.write(b), GlobalPortalSyncPacket::read
        );
        
        public static GlobalPortalSyncPacket read(FriendlyByteBuf buf) {
            int dimId = buf.readVarInt();
            CompoundTag compoundTag = buf.readNbt();
            return new GlobalPortalSyncPacket(dimId, compoundTag);
        }
        
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(dimensionId);
            buf.writeNbt(data);
        }
        
        @Environment(EnvType.CLIENT)
        public void handle() {
            ResourceKey<Level> dim = PortalAPI.clientIntToDimKey(dimensionId);
            
            ClientGlobalPortalStorage.receiveGlobalPortalSync(dim, data);
        }
        
        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
    /**
     * server to client
     * {@link ClientboundAddEntityPacket}
     * This packet is redirected, so there is no need to contain dimension id
     */
    public static record PortalSyncPacket(
        int id,
        UUID uuid,
        EntityType<?> entityType,
        int dimensionId,
        double x,
        double y,
        double z,
        CompoundTag extraData
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<PortalSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                McHelper.newResourceLocation("imm_ptl:spawn_portal")
            );
        
        public static final StreamCodec<RegistryFriendlyByteBuf, PortalSyncPacket> CODEC = StreamCodec.of(
            (b, p) -> p.write(b), PortalSyncPacket::read
        );
        
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeUUID(uuid);
            ByteBufCodecs.registry(Registries.ENTITY_TYPE).encode(buf, entityType);
            buf.writeVarInt(dimensionId);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeNbt(extraData);
        }
        
        public static PortalSyncPacket read(RegistryFriendlyByteBuf buf) {
            int id = buf.readVarInt();
            UUID uuid = buf.readUUID();
            EntityType<?> type = ByteBufCodecs.registry(Registries.ENTITY_TYPE).decode(buf);
            int dimensionId = buf.readVarInt();
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            CompoundTag extraData = buf.readNbt();
            return new PortalSyncPacket(id, uuid, type, dimensionId, x, y, z, extraData);
        }
        
        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
    
    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(CompanionPayloads.Status.TYPE, CompanionPayloads.Status.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionPayloads.Links.TYPE, CompanionPayloads.Links.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionPayloads.EndLinks.TYPE, CompanionPayloads.EndLinks.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionPayloads.Redirected.TYPE, CompanionPayloads.Redirected.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionPayloads.Arrived.TYPE, CompanionPayloads.Arrived.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CompanionPayloads.Interact.TYPE, CompanionPayloads.Interact.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CompanionPayloads.Teleport.TYPE, CompanionPayloads.Teleport.CODEC);
        
        PayloadTypeRegistry.serverboundPlay().register(
            TeleportPacket.TYPE, TeleportPacket.CODEC
        );
        
        PayloadTypeRegistry.clientboundPlay().register(
            GlobalPortalSyncPacket.TYPE, GlobalPortalSyncPacket.CODEC
        );
        
        PayloadTypeRegistry.clientboundPlay().register(
            PortalSyncPacket.TYPE, PortalSyncPacket.CODEC
        );
        
        ServerPlayNetworking.registerGlobalReceiver(
            TeleportPacket.TYPE,
            (packet, c) -> packet.handle(c.player())
        );
    }
    
    public static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(
            GlobalPortalSyncPacket.TYPE,
            (packet, c) -> packet.handle()
        );
        
        ClientPlayNetworking.registerGlobalReceiver(
            PortalSyncPacket.TYPE,
            (packet, c) -> ClientImmPtlNetworking.handlePortalSync(packet)
        );
    }
    
}
