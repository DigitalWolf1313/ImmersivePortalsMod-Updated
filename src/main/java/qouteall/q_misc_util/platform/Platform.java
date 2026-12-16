package qouteall.q_misc_util.platform;

import com.mojang.brigadier.arguments.ArgumentType;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/**
 * Queries that depend on the mod loader.
 * Each loader project provides {@code qouteall.q_misc_util.platform.PlatformImpl}.
 */
public interface Platform {
    String IMM_PTL_MOD_ID = "immersive_portals_updated";
    
    /**
     * The implementation is found by class name.
     * That makes it usable in mixin plugins, which load before any mod entry point.
     */
    static Platform get() {
        return PlatformHolder.INSTANCE;
    }
    
    boolean isModLoaded(String modId);
    
    Path getGameDir();
    
    boolean isDedicatedServer();
    
    boolean isDevEnv();
    
    /**
     * Returns null when the mod is not loaded.
     */
    @Nullable
    String getModVersion(String modId);
    
    @Nullable
    String getModName(String modId);
    
    /**
     * Returns the icon path inside the mod jar, for example {@code assets/modid/icon.png}.
     * Returns null when the mod has no icon.
     */
    @Nullable
    String getModIconPath(String modId);
    
    List<String> getLoadedModIds();
    
    /**
     * Returns the number of mods that are not nested inside another mod's jar.
     */
    int getTopLevelModCount();
    
    boolean isNestedJar(String modId);
    
    /**
     * Compares the versions using the loader's version rules.
     * Throws {@link IllegalArgumentException} when a version cannot be parsed.
     */
    int compareVersions(String a, String b);
    
    boolean isQuilt();
    
    /**
     * Registers the argument type together with the class mapping that command syncing needs.
     * Must be called while the registries are unfrozen.
     */
    <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>> void registerArgumentType(
        ResourceLocation id, Class<A> clazz, ArgumentTypeInfo<A, T> info
    );
    
    CreativeModeTab.Builder newCreativeTabBuilder();
    
    boolean canSendConfigurationPayload(
        ServerConfigurationPacketListenerImpl handler, CustomPacketPayload.Type<?> type
    );
    
    /**
     * Sends the loader's per-chunk data that normally follows a chunk packet.
     */
    void syncChunkData(ServerPlayer player, LevelChunk chunk);
}
