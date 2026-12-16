package qouteall.imm_ptl.core.platform_specific;

import qouteall.q_misc_util.platform.Platform;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.custom_portal_gen.PortalGenInfo;
import qouteall.q_misc_util.Helper;

import java.nio.file.Path;
import java.util.List;
import qouteall.q_misc_util.platform.PlatformClient;

public class O_O {
    public static boolean isDimensionalThreadingPresent = false;
    
    public static boolean isForge() {
        return false;
    }
    
    @Environment(EnvType.CLIENT)
    public static void onPlayerChangeDimensionClient(
        ResourceKey<Level> from, ResourceKey<Level> to
    ) {
        RequiemCompat.onPlayerTeleportedClient();
    }
    
    public static void onPlayerTravelOnServer(
        ServerPlayer player,
        ServerLevel fromWorld, ServerLevel toWorld
    ) {
        RequiemCompat.onPlayerTeleportedServer(player);
    }
    
    public static Path getGameDir() {
        return Platform.get().getGameDir();
    }
    
    private static final BlockState obsidianState = Blocks.OBSIDIAN.defaultBlockState();
    
    public static boolean isObsidian(BlockState blockState) {
        return blockState == obsidianState;
    }
    
    public static void postClientChunkLoadEvent(LevelChunk chunk) {
        PlatformClient.get().postClientChunkLoad(chunk);
    }
    
    public static void postClientChunkUnloadEvent(LevelChunk chunk) {
        PlatformClient.get().postClientChunkUnload(chunk);
    }
    
    public static boolean isDedicatedServer() {
        return Platform.get().isDedicatedServer();
    }
    
    public static void postPortalSpawnEventForge(PortalGenInfo info) {
    
    }
    
    @Environment(EnvType.CLIENT)
    public static ClientChunkCache createMyClientChunkManager(ClientLevel world, int loadDistance) {
        return new ImmPtlClientChunkMap(world, loadDistance);
    }
    
    private static final boolean IS_PEHKUI_PRESENT =
        Platform.get().isModLoaded("pehkui");
    
    public static boolean getIsPehkuiPresent() {
        return IS_PEHKUI_PRESENT;
    }
    
    @Nullable
    public static String getImmPtlModInfoUrl() {
        String gameVersion = SharedConstants.getCurrentVersion().getName();
        
        if (O_O.isForge()) {
            return "https://qouteall.fun/immptl_info/forge-%s.json".formatted(gameVersion);
        }
        else {
            // it's in github pages
            // https://github.com/DigitalWolf1313/immptl_info
            return "https://raw.githubusercontent.com/Digitalgaming1/immptl_info/main/%s.json".formatted(gameVersion);
        }
    }
    
    public static boolean isModLoadedWithinVersion(String modId, @Nullable String startVersion, @Nullable String endVersion) {
        String version = Platform.get().getModVersion(modId);
        if (version == null) {
            return false;
        }
        
        try {
            if (startVersion != null && Platform.get().compareVersions(startVersion, version) > 0) {
                return false;
            }
            
            if (endVersion != null && Platform.get().compareVersions(endVersion, version) < 0) {
                return false;
            }
        }
        catch (IllegalArgumentException e) {
            e.printStackTrace();
        }
        
        return true;
    }
    
    private static final Pattern IMM_PTL_VERSION_PATTERN =
        Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+].*)?$");
    
    public static @NotNull ImmPtlNetworkConfig.ModVersion getImmPtlVersion() {
        String version = getImmPtlVersionStr();
        
        Matcher matcher = IMM_PTL_VERSION_PATTERN.matcher(version);
        if (!matcher.matches()) {
            // The version is an unreplaced placeholder in the dev environment.
            if (!version.startsWith("$")) {
                Helper.LOGGER.error(
                    "immersive portals version {} is not in regular form", version
                );
            }
            return ImmPtlNetworkConfig.ModVersion.OTHER;
        }
        
        return new ImmPtlNetworkConfig.ModVersion(
            Integer.parseInt(matcher.group(1)),
            Integer.parseInt(matcher.group(2)),
            Integer.parseInt(matcher.group(3))
        );
    }
    
    public static String getImmPtlVersionStr() {
        String version = Platform.get().getModVersion(Platform.IMM_PTL_MOD_ID);
        if (version == null) {
            throw new IllegalStateException("Immersive Portals mod container not found");
        }
        return version;
    }
    
    public static boolean shouldUpdateImmPtl(String latestReleaseVersion) {
        if (Platform.get().isDevEnv()) {
            return false;
        }
        
        try {
            return Platform.get().compareVersions(latestReleaseVersion, getImmPtlVersionStr()) > 0;
        }
        catch (IllegalArgumentException e) {
            e.printStackTrace();
            return false;
        }
    }
    
    public static String getModDownloadLink() {
        return "https://modrinth.com/mod/immersive-portals-updated";
    }
    
    public static String getIssueLink() {
        return "https://github.com/DigitalWolf1313/ImmersivePortalsMod-Updated/issues";
    }
    
    @Nullable
    public static ResourceLocation getModIconLocation(String modid) {
        String path = Platform.get().getModIconPath(modid);
        if (path == null) {
            return null;
        }
        
        // For example, if the icon path is "assets/modid/icon.png"
        // then the result should be modid:icon.png
        
        if (path.startsWith("/")) {
            path = path.substring(1);
        }
        if (path.startsWith("assets")) {
            path = path.substring("assets".length());
        }
        if (path.startsWith("/")) {
            path = path.substring(1);
        }
        String[] parts = path.split("/");
        if (parts.length != 2) {
            return null;
        }
        return McHelper.newResourceLocation(parts[0], parts[1]);
    }
    
    @Nullable
    public static String getModName(String modid) {
        return Platform.get().getModName(modid);
    }
    
    // Most Quilt installations use Quilted Fabric API.
    public static boolean isQuilt() {
        return Platform.get().isQuilt();
    }
    
    public static List<String> getLoadedModIds() {
        return Platform.get().getLoadedModIds();
    }
    
    public static boolean allowTeleportingEntity(Entity entity, Portal portal) {
        // ForgeHooks.onTravelToDimension() on Forge
        return true;
    }
    
    public static boolean isDevEnv() {
        return Platform.get().isDevEnv();
    }
}
