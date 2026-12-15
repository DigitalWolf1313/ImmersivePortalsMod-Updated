package qouteall.q_misc_util.platform;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.impl.attachment.AttachmentTargetImpl;
import net.fabricmc.fabric.impl.attachment.sync.AttachmentChange;
import net.fabricmc.fabric.impl.attachment.sync.AttachmentSync;
import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import com.mojang.brigadier.arguments.ArgumentType;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.ArrayList;

public class PlatformImpl implements Platform {
    private final FabricLoader loader = FabricLoader.getInstance();
    
    @Override
    public boolean isModLoaded(String modId) {
        return loader.isModLoaded(modId);
    }
    
    @Override
    public Path getGameDir() {
        return loader.getGameDir();
    }
    
    @Override
    public boolean isDedicatedServer() {
        return loader.getEnvironmentType() == EnvType.SERVER;
    }
    
    @Override
    public boolean isDevEnv() {
        return loader.isDevelopmentEnvironment();
    }
    
    @Nullable
    @Override
    public String getModVersion(String modId) {
        return loader.getModContainer(modId)
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse(null);
    }
    
    @Nullable
    @Override
    public String getModName(String modId) {
        return loader.getModContainer(modId)
            .map(c -> c.getMetadata().getName())
            .orElse(null);
    }
    
    @Nullable
    @Override
    public String getModIconPath(String modId) {
        return loader.getModContainer(modId)
            .flatMap(c -> c.getMetadata().getIconPath(512))
            .orElse(null);
    }
    
    @Override
    public List<String> getLoadedModIds() {
        return loader.getAllMods().stream()
            .map(c -> c.getMetadata().getId()).sorted().toList();
    }
    
    @Override
    public int getTopLevelModCount() {
        return (int) loader.getAllMods().stream()
            .filter(c -> c.getContainingMod().isEmpty()).count();
    }
    
    @Override
    public boolean isNestedJar(String modId) {
        return loader.getModContainer(modId)
            .map((ModContainer c) -> c.getContainingMod().isPresent())
            .orElse(false);
    }
    
    @Override
    public int compareVersions(String a, String b) {
        try {
            return Version.parse(a).compareTo(Version.parse(b));
        }
        catch (VersionParsingException e) {
            throw new IllegalArgumentException(e);
        }
    }
    
    @Override
    public <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>> void registerArgumentType(
        Identifier id, Class<A> clazz, ArgumentTypeInfo<A, T> info
    ) {
        ArgumentTypeRegistry.registerArgumentType(id, clazz, info);
    }
    
    @Override
    public boolean isQuilt() {
        return loader.isModLoaded("quilted_fabric_api");
    }
    
    @Override
    public CreativeModeTab.Builder newCreativeTabBuilder() {
        return FabricCreativeModeTab.builder();
    }
    
    @Override
    public boolean canSendConfigurationPayload(
        ServerConfigurationPacketListenerImpl handler, CustomPacketPayload.Type<?> type
    ) {
        return ServerConfigurationNetworking.canSend(handler, type);
    }
    
    @Override
    public void syncChunkData(ServerPlayer player, LevelChunk chunk) {
        List<AttachmentChange> changes = new ArrayList<>();
        ((AttachmentTargetImpl) chunk).fabric_computeInitialSyncChanges(player, changes::add);
        
        if (!changes.isEmpty()) {
            AttachmentSync.trySync(changes, player);
        }
    }
}
