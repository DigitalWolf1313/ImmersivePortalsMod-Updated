package qouteall.imm_ptl.core.portal_memory;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Saves the portal memory of each server address. Files of another protocol version are ignored. */
@Environment(EnvType.CLIENT)
class PortalMemoryStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger(PortalMemoryStorage.class);
    
    /** A single thread keeps writes of the same file in order. */
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ImmPtl Portal Memory");
        thread.setDaemon(true);
        return thread;
    });
    
    private interface Body {
        void write(DataOutputStream out) throws IOException;
    }
    
    private final Path folder;
    
    private PortalMemoryStorage(Path folder) {
        this.folder = folder;
    }
    
    /** Returns null when there is no server address to save under. */
    static @Nullable PortalMemoryStorage forCurrentServer() {
        var server = Minecraft.getInstance().getCurrentServer();
        if (server == null) {
            return null;
        }
        String name = server.ip.toLowerCase().replaceAll("[^a-z0-9.-]", "_");
        return new PortalMemoryStorage(
            Minecraft.getInstance().gameDirectory.toPath().resolve("immersive_portals_memory").resolve(name)
        );
    }
    
    void saveIndex(
        Map<ResourceKey<Level>, ResourceKey<DimensionType>> dimTypes,
        Map<ClientPortalMemory.End, ClientPortalMemory.End> links
    ) {
        var types = Map.copyOf(dimTypes);
        var copiedLinks = Map.copyOf(links);
        write("index.gz", out -> {
            out.writeInt(types.size());
            for (var e : types.entrySet()) {
                out.writeUTF(e.getKey().identifier().toString());
                out.writeUTF(e.getValue().identifier().toString());
            }
            out.writeInt(copiedLinks.size());
            for (var e : copiedLinks.entrySet()) {
                writeEnd(out, e.getKey());
                writeEnd(out, e.getValue());
            }
        });
    }
    
    void loadIndex(
        Map<ResourceKey<Level>, ResourceKey<DimensionType>> dimTypes,
        Map<ClientPortalMemory.End, ClientPortalMemory.End> links
    ) {
        try (DataInputStream in = open("index.gz")) {
            if (in == null) {
                return;
            }
            for (int i = in.readInt(); i > 0; i--) {
                dimTypes.put(
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(in.readUTF())),
                    ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.parse(in.readUTF()))
                );
            }
            for (int i = in.readInt(); i > 0; i--) {
                links.put(readEnd(in), readEnd(in));
            }
        }
        catch (Exception e) {
            LOGGER.error("Failed to load the portal memory index", e);
        }
    }
    
    void saveClocks(Map<ResourceKey<WorldClock>, ClientPortalMemory.KnownClock> clocks) {
        var copy = Map.copyOf(clocks);
        write("clocks.gz", out -> {
            out.writeInt(copy.size());
            for (var e : copy.entrySet()) {
                out.writeUTF(e.getKey().identifier().toString());
                out.writeLong(e.getValue().totalTicks());
                out.writeFloat(e.getValue().rate());
                out.writeLong(e.getValue().gameTime());
                out.writeLong(e.getValue().millis());
            }
        });
    }
    
    void loadClocks(Map<ResourceKey<WorldClock>, ClientPortalMemory.KnownClock> clocks) {
        try (DataInputStream in = open("clocks.gz")) {
            if (in == null) {
                return;
            }
            for (int i = in.readInt(); i > 0; i--) {
                clocks.put(
                    ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse(in.readUTF())),
                    new ClientPortalMemory.KnownClock(in.readLong(), in.readFloat(), in.readLong(), in.readLong())
                );
            }
        }
        catch (Exception e) {
            LOGGER.error("Failed to load the portal memory clocks", e);
        }
    }
    
    /** The packets are encoded on the calling thread because encoding needs the registries. */
    void saveView(ClientPortalMemory.End end, List<ClientboundLevelChunkWithLightPacket> packets) {
        var registries = Minecraft.getInstance().getConnection().registryAccess();
        List<byte[]> encoded = new ArrayList<>();
        for (var packet : packets) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf, packet);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            buf.release();
            encoded.add(bytes);
        }
        write(viewName(end), out -> {
            out.writeInt(encoded.size());
            for (byte[] bytes : encoded) {
                out.writeInt(bytes.length);
                out.write(bytes);
            }
        });
    }
    
    /** Returns null when the view is missing or unreadable. */
    @Nullable List<ClientboundLevelChunkWithLightPacket> loadView(ClientPortalMemory.End end) {
        var registries = Minecraft.getInstance().getConnection().registryAccess();
        try (DataInputStream in = open(viewName(end))) {
            if (in == null) {
                return null;
            }
            List<ClientboundLevelChunkWithLightPacket> result = new ArrayList<>();
            for (int i = in.readInt(); i > 0; i--) {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                var buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registries);
                result.add(ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buf));
            }
            return result;
        }
        catch (Exception e) {
            LOGGER.error("Failed to load the portal view {}", end, e);
            return null;
        }
    }
    
    private static String viewName(ClientPortalMemory.End end) {
        BlockPos min = end.min();
        String dim = end.dim().identifier().toString().replaceAll("[^a-z0-9.-]", "_");
        return dim + "_" + min.getX() + "_" + min.getY() + "_" + min.getZ() + ".view.gz";
    }
    
    private static void writeEnd(DataOutputStream out, ClientPortalMemory.End end) throws IOException {
        out.writeUTF(end.dim().identifier().toString());
        out.writeLong(end.min().asLong());
        out.writeBoolean(end.axis() == Direction.Axis.X);
        out.writeInt(end.width());
        out.writeInt(end.height());
    }
    
    private static ClientPortalMemory.End readEnd(DataInputStream in) throws IOException {
        return new ClientPortalMemory.End(
            ResourceKey.create(Registries.DIMENSION, Identifier.parse(in.readUTF())),
            BlockPos.of(in.readLong()),
            in.readBoolean() ? Direction.Axis.X : Direction.Axis.Z,
            in.readInt(),
            in.readInt()
        );
    }
    
    private void write(String name, Body body) {
        WRITER.execute(() -> {
            try {
                Files.createDirectories(folder);
                Path temp = folder.resolve(name + ".tmp");
                try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(temp)))) {
                    out.writeInt(SharedConstants.getProtocolVersion());
                    body.write(out);
                }
                Files.move(temp, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (IOException e) {
                LOGGER.error("Failed to save {}", name, e);
            }
        });
    }
    
    private @Nullable DataInputStream open(String name) throws IOException {
        Path path = folder.resolve(name);
        if (!Files.exists(path)) {
            return null;
        }
        var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(path)));
        if (in.readInt() != SharedConstants.getProtocolVersion()) {
            in.close();
            return null;
        }
        return in;
    }
}
