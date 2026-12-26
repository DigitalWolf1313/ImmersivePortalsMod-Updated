package qouteall.imm_ptl.core.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The protocol between the server companion and Immersive Portals clients. */
public final class CompanionPayloads {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("ipu_companion", path));
    }
    
    /** One side of a link. The min is the lowest portal block. */
    public record End(
        ResourceKey<Level> dim, ResourceKey<DimensionType> dimType,
        BlockPos min, boolean alongX, int width, int height
    ) {
        void write(RegistryFriendlyByteBuf b) {
            b.writeResourceKey(dim);
            b.writeResourceKey(dimType);
            b.writeBlockPos(min);
            b.writeBoolean(alongX);
            b.writeVarInt(width);
            b.writeVarInt(height);
        }
        
        static End read(RegistryFriendlyByteBuf b) {
            return new End(
                b.readResourceKey(Registries.DIMENSION), b.readResourceKey(Registries.DIMENSION_TYPE),
                b.readBlockPos(), b.readBoolean(), b.readVarInt(), b.readVarInt()
            );
        }
    }
    
    public record Link(End from, End to) {}
    
    /** The server's settings, which are sent on join. */
    public record Status(boolean enabled, boolean portalMemory, boolean interactions) implements CustomPacketPayload {
        public static final Type<Status> TYPE = CompanionPayloads.type("status");
        public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeBoolean(p.enabled);
                b.writeBoolean(p.portalMemory);
                b.writeBoolean(p.interactions);
            },
            b -> new Status(b.readBoolean(), b.readBoolean(), b.readBoolean())
        );
        
        @Override
        public Type<Status> type() {
            return TYPE;
        }
    }
    
    /** The full list of links, which replaces the previous one. */
    public record Links(List<Link> links) implements CustomPacketPayload {
        public static final Type<Links> TYPE = CompanionPayloads.type("links");
        public static final StreamCodec<RegistryFriendlyByteBuf, Links> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeVarInt(p.links.size());
                for (Link link : p.links) {
                    link.from().write(b);
                    link.to().write(b);
                }
            },
            b -> {
                int size = b.readVarInt();
                List<Link> links = new ArrayList<>();
                for (int i = 0; i < size; i++) {
                    links.add(new Link(End.read(b), End.read(b)));
                }
                return new Links(links);
            }
        );
        
        @Override
        public Type<Links> type() {
            return TYPE;
        }
    }
    
    /**
     * A horizontal end portal and where it leads.
     * The from min is the corner with the lowest x and z, and its height is the size along z.
     */
    public record EndLink(End from, End to, Vec3 destination) {}
    
    /** The full list of end portal links, which replaces the previous one. */
    public record EndLinks(List<EndLink> links) implements CustomPacketPayload {
        public static final Type<EndLinks> TYPE = CompanionPayloads.type("end_links");
        public static final StreamCodec<RegistryFriendlyByteBuf, EndLinks> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeVarInt(p.links.size());
                for (EndLink link : p.links) {
                    link.from().write(b);
                    link.to().write(b);
                    b.writeDouble(link.destination().x);
                    b.writeDouble(link.destination().y);
                    b.writeDouble(link.destination().z);
                }
            },
            b -> {
                int size = b.readVarInt();
                List<EndLink> links = new ArrayList<>();
                for (int i = 0; i < size; i++) {
                    links.add(new EndLink(
                        End.read(b), End.read(b), new Vec3(b.readDouble(), b.readDouble(), b.readDouble())
                    ));
                }
                return new EndLinks(links);
            }
        );
        
        @Override
        public Type<EndLinks> type() {
            return TYPE;
        }
    }
    
    /** A vanilla packet that belongs to the given dimension. */
    public record Redirected(
        ResourceKey<Level> dim, Packet<? super ClientGamePacketListener> packet
    ) implements CustomPacketPayload {
        public static final Type<Redirected> TYPE = CompanionPayloads.type("redirected");
        private static final ProtocolInfo<ClientGamePacketListener> PROTOCOL =
            GameProtocols.CLIENTBOUND_TEMPLATE.bind(buf -> (RegistryFriendlyByteBuf) buf);
        public static final StreamCodec<RegistryFriendlyByteBuf, Redirected> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeResourceKey(p.dim);
                PROTOCOL.codec().encode(b, p.packet);
            },
            b -> new Redirected(b.readResourceKey(Registries.DIMENSION), PROTOCOL.codec().decode(b))
        );
        
        @Override
        public Type<Redirected> type() {
            return TYPE;
        }
    }
    
    /** The server has moved the player, so the vanilla packets that follow belong to this dimension. */
    public record Arrived(ResourceKey<Level> dim) implements CustomPacketPayload {
        public static final Type<Arrived> TYPE = CompanionPayloads.type("arrived");
        public static final StreamCodec<RegistryFriendlyByteBuf, Arrived> CODEC = CustomPacketPayload.codec(
            (p, b) -> b.writeResourceKey(p.dim),
            b -> new Arrived(b.readResourceKey(Registries.DIMENSION))
        );
        
        @Override
        public Type<Arrived> type() {
            return TYPE;
        }
    }
    
    /** A portal that the view ray passed through, named by its side that the ray entered. */
    public record Step(ResourceKey<Level> dim, BlockPos min) {}
    
    /** A vanilla packet that acts on the world at the far end of the given portals. */
    public record Interact(
        List<Step> path, Packet<?> packet
    ) implements CustomPacketPayload {
        public static final Type<Interact> TYPE = CompanionPayloads.type("interact");
        
        private record Kind<T extends Packet<?>>(Class<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            void write(RegistryFriendlyByteBuf b, Packet<?> packet) {
                codec.encode(b, type.cast(packet));
            }
        }
        
        private static final List<Kind<?>> KINDS = List.of(
            new Kind<>(ServerboundUseItemOnPacket.class, ServerboundUseItemOnPacket.STREAM_CODEC),
            new Kind<>(ServerboundPlayerActionPacket.class, ServerboundPlayerActionPacket.STREAM_CODEC),
            new Kind<>(ServerboundUseItemPacket.class, ServerboundUseItemPacket.STREAM_CODEC),
            new Kind<>(ServerboundAttackPacket.class, ServerboundAttackPacket.STREAM_CODEC),
            new Kind<>(ServerboundInteractPacket.class, ServerboundInteractPacket.STREAM_CODEC),
            new Kind<>(ServerboundPickItemFromBlockPacket.class, ServerboundPickItemFromBlockPacket.STREAM_CODEC),
            new Kind<>(ServerboundPickItemFromEntityPacket.class, ServerboundPickItemFromEntityPacket.STREAM_CODEC)
        );
        
        public static boolean supports(Packet<?> packet) {
            return KINDS.stream().anyMatch(k -> k.type().isInstance(packet));
        }
        
        public static final StreamCodec<RegistryFriendlyByteBuf, Interact> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeVarInt(p.path.size());
                for (Step step : p.path) {
                    b.writeResourceKey(step.dim());
                    b.writeBlockPos(step.min());
                }
                for (int i = 0; i < KINDS.size(); i++) {
                    if (KINDS.get(i).type().isInstance(p.packet)) {
                        b.writeByte(i);
                        KINDS.get(i).write(b, p.packet);
                        return;
                    }
                }
                throw new IllegalStateException("Unsupported packet " + p.packet);
            },
            b -> {
                List<Step> path = new ArrayList<>();
                for (int i = b.readVarInt(); i > 0; i--) {
                    path.add(new Step(b.readResourceKey(Registries.DIMENSION), b.readBlockPos()));
                }
                return new Interact(path, KINDS.get(b.readByte()).codec().decode(b));
            }
        );
        
        @Override
        public Type<Interact> type() {
            return TYPE;
        }
    }
    
    /** The client crossed the portal whose lowest block is at fromMin. */
    public record Teleport(
        ResourceKey<Level> fromDim, BlockPos fromMin, Vec3 newEyePos
    ) implements CustomPacketPayload {
        public static final Type<Teleport> TYPE = CompanionPayloads.type("teleport");
        public static final StreamCodec<RegistryFriendlyByteBuf, Teleport> CODEC = CustomPacketPayload.codec(
            (p, b) -> {
                b.writeResourceKey(p.fromDim);
                b.writeBlockPos(p.fromMin);
                b.writeDouble(p.newEyePos.x);
                b.writeDouble(p.newEyePos.y);
                b.writeDouble(p.newEyePos.z);
            },
            b -> new Teleport(
                b.readResourceKey(Registries.DIMENSION), b.readBlockPos(),
                new Vec3(b.readDouble(), b.readDouble(), b.readDouble())
            )
        );
        
        @Override
        public Type<Teleport> type() {
            return TYPE;
        }
    }
}
