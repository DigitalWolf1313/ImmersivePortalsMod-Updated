package qouteall.q_misc_util.platform;

import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.brigadier.arguments.ArgumentType;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.moddiscovery.ModInfo;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.event.EventHooks;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/**
 * Mixin plugins use this before the mod list is complete, so it only reads the loading mod list.
 */
public class PlatformImpl implements Platform {
    private static List<ModInfo> mods() {
        return FMLLoader.getLoadingModList().getMods();
    }
    
    @Nullable
    private static ModInfo mod(String modId) {
        return mods().stream().filter(m -> m.getModId().equals(modId)).findFirst().orElse(null);
    }
    
    private static boolean isNested(ModInfo mod) {
        return mod.getOwningFile().getFile().getDiscoveryAttributes().parent() != null;
    }
    
    @Override
    public boolean isModLoaded(String modId) {
        return mod(modId) != null;
    }
    
    @Override
    public Path getGameDir() {
        return FMLPaths.GAMEDIR.get();
    }
    
    @Override
    public boolean isDedicatedServer() {
        return FMLEnvironment.dist == Dist.DEDICATED_SERVER;
    }
    
    @Override
    public boolean isDevEnv() {
        return !FMLEnvironment.production;
    }
    
    @Nullable
    @Override
    public String getModVersion(String modId) {
        ModInfo mod = mod(modId);
        return mod == null ? null : mod.getVersion().toString();
    }
    
    @Nullable
    @Override
    public String getModName(String modId) {
        ModInfo mod = mod(modId);
        return mod == null ? null : mod.getDisplayName();
    }
    
    @Nullable
    @Override
    public String getModIconPath(String modId) {
        ModInfo mod = mod(modId);
        if (mod == null) {
            return null;
        }
        return mod.<String>getConfigElement("iconFile").or(mod::getLogoFile).orElse(null);
    }
    
    @Override
    public List<String> getLoadedModIds() {
        return mods().stream().map(ModInfo::getModId).sorted().toList();
    }
    
    @Override
    public int getTopLevelModCount() {
        return (int) mods().stream().filter(m -> !isNested(m)).count();
    }
    
    @Override
    public boolean isNestedJar(String modId) {
        ModInfo mod = mod(modId);
        return mod != null && isNested(mod);
    }
    
    @Override
    public int compareVersions(String a, String b) {
        return new ComparableVersion(a).compareTo(new ComparableVersion(b));
    }
    
    @Override
    public <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>> void registerArgumentType(
        ResourceLocation id, Class<A> clazz, ArgumentTypeInfo<A, T> info
    ) {
        Registry.register(BuiltInRegistries.COMMAND_ARGUMENT_TYPE, id, ArgumentTypeInfos.registerByClass(clazz, info));
    }
    
    @Override
    public boolean isQuilt() {
        return false;
    }
    
    @Override
    public CreativeModeTab.Builder newCreativeTabBuilder() {
        return CreativeModeTab.builder();
    }
    
    @Override
    public boolean canSendConfigurationPayload(
        ServerConfigurationPacketListenerImpl handler, CustomPacketPayload.Type<?> type
    ) {
        return ((ICommonPacketListener) handler).hasChannel(type);
    }
    
    @Override
    public void syncChunkData(ServerPlayer player, LevelChunk chunk) {
        // It syncs the data attachments and notifies other mods, like vanilla chunk sending does.
        EventHooks.fireChunkSent(player, chunk, player.serverLevel());
    }
}
