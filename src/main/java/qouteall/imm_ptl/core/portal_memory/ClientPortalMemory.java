package qouteall.imm_ptl.core.portal_memory;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.util.ArrayList;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.world.level.ChunkPos;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shows a remembered view through nether portals on servers without Immersive Portals.
 * Chunks are remembered when the player leaves a dimension, so the view is only as new as the last visit.
 * The memory is saved for each server address.
 */
@Environment(EnvType.CLIENT)
public class ClientPortalMemory {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientPortalMemory.class);
    private static final int CHUNK_RADIUS = 6;
    private static final int ARRIVAL_TIMEOUT_TICKS = 200;
    /** The default survival delay. The client cannot read the server's game rule. */
    private static final int TELEPORT_TICKS = 80;
    private static final int BAR_LENGTH = 20;
    /** The portals are one-sided, so the view fades out before the camera crosses them. */
    private static final double VIEW_FADE_DISTANCE = 0.8;
    /** The player's delay between two portal uses. */
    private static final int PORTAL_COOLDOWN_TICKS = 10;
    /** The server removes this much progress for each tick outside a portal. */
    private static final int PROGRESS_DECAY = 4;
    
    /** The portal block rectangle of one side. The min is the lowest corner. */
    record End(ResourceKey<Level> dim, BlockPos min, Direction.Axis axis, int width, int height) {
        Direction right() {
            return axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        }
        
        BlockPos at(int w, int h) {
            return min.relative(right(), w).above(h);
        }
        
        /** Returns the full block cells, which the server counts as inside even beside the thin portal. */
        AABB blockArea() {
            double x = axis == Direction.Axis.X ? width : 1;
            double z = axis == Direction.Axis.X ? 1 : width;
            return AABB.ofSize(center(), x, height, z);
        }
        
        Vec3 center() {
            double along = width / 2.0;
            return axis == Direction.Axis.X ?
                new Vec3(min.getX() + along, min.getY() + height / 2.0, min.getZ() + 0.5) :
                new Vec3(min.getX() + 0.5, min.getY() + height / 2.0, min.getZ() + along);
        }
    }
    
    private static final Map<ResourceKey<Level>, ResourceKey<DimensionType>> dimTypes = new HashMap<>();
    private static final Map<End, End> links = new HashMap<>();
    private static final Map<End, List<ClientboundLevelChunkWithLightPacket>> views = new HashMap<>();
    private static final Map<End, List<Portal>> spawned = new HashMap<>();
    private static final Map<End, ClientLevel> loadedInto = new HashMap<>();
    
    private static @Nullable End departedFrom;
    private static int arrivalTicks;
    private static int nextEntityId = -1_000_000;
    
    private static boolean storageOpened;
    private static @Nullable PortalMemoryStorage storage;
    
    /** Is the other side of the portal that the player is going through, when its view is remembered. */
    private static @Nullable End expectedArrival;
    private static boolean positionReceived;
    
    /** These chunks were filled from memory and have not been sent by the server yet. */
    private static final Set<ChunkPos> prefilled = new HashSet<>();
    private static @Nullable ClientLevel prefilledLevel;
    private static int prefillTicks;
    
    /** Mirrors the server's portal progress, which drains slowly after the player steps out. */
    private static int portalTime;
    /** Mirrors the server's portal cooldown, which restarts while the player stays in a portal. */
    private static int portalCooldown;
    private static boolean barShown;
    
    private static @Nullable ClientWorldLoader.WorldRenderers adoptedRenderers;
    private static boolean worldAdopted;
    /** The world that was left, which stays loaded as the view through the arrival portal. */
    private static @Nullable ClientLevel keptWorld;
    private static @Nullable ClientWorldLoader.WorldRenderers keptRenderers;
    
    public static void init() {
        IPGlobal.POST_CLIENT_TICK_EVENT.register(ClientPortalMemory::tick);
        
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            spawned.clear();
            loadedInto.clear();
        });
        
        IPCGlobal.CLIENT_EXIT_EVENT.register(() -> {
            dimTypes.clear();
            links.clear();
            views.clear();
            departedFrom = null;
            expectedArrival = null;
            storage = null;
            storageOpened = false;
            prefilled.clear();
            prefilledLevel = null;
            portalTime = 0;
            portalCooldown = 0;
            barShown = false;
        });
    }
    
    private static void openStorage() {
        if (!storageOpened) {
            storageOpened = true;
            storage = PortalMemoryStorage.forCurrentServer();
            if (storage != null) {
                storage.loadIndex(dimTypes, links);
            }
        }
    }
    
    private static @Nullable List<ClientboundLevelChunkWithLightPacket> getView(End end) {
        var view = views.get(end);
        if (view == null && storage != null) {
            view = storage.loadView(end);
            if (view != null) {
                views.put(end, view);
            }
        }
        return view;
    }
    
    private static void saveIndex() {
        if (storage != null) {
            storage.saveIndex(dimTypes, links);
        }
    }
    
    public static boolean shouldSkipLoadingScreen() {
        return expectedArrival != null;
    }
    
    /**
     * Returns the world that already shows the destination through the portal, keeping its built chunks.
     * Returns the fresh world when there is none.
     * This must be called before the cleanup disposes the secondary worlds.
     */
    public static ClientLevel adoptRememberedWorld(ClientLevel fresh) {
        End arrival = expectedArrival;
        if (arrival == null || arrival.dim() != fresh.dimension()) {
            return fresh;
        }
        ClientLevel world = loadedInto.get(arrival);
        if (world == null) {
            return fresh;
        }
        adoptedRenderers = ClientWorldLoader.detachWorld(arrival.dim());
        worldAdopted = adoptedRenderers != null;
        if (!worldAdopted) {
            return fresh;
        }
        
        // Detaching also stops the cleanup from releasing the built chunks of the world being left.
        keptWorld = Minecraft.getInstance().level;
        keptRenderers = ClientWorldLoader.detachWorld(keptWorld.dimension());
        return world;
    }
    
    public static @Nullable ClientWorldLoader.WorldRenderers takeAdoptedRenderers() {
        ClientWorldLoader.WorldRenderers result = adoptedRenderers;
        adoptedRenderers = null;
        return result;
    }
    
    /** This runs after the respawn because the world loader needs the new player. */
    private static void reattachKeptWorld() {
        ClientLevel world = keptWorld;
        ClientWorldLoader.WorldRenderers renderers = keptRenderers;
        End from = departedFrom;
        keptWorld = null;
        keptRenderers = null;
        if (world == null || renderers == null) {
            return;
        }
        
        // The server sends no updates for this world, so its entities would be stuck in place.
        List<Entity> entities = new ArrayList<>();
        world.entitiesForRendering().forEach(entities::add);
        entities.forEach(e -> world.removeEntity(e.getId(), Entity.RemovalReason.CHANGED_DIMENSION));
        
        ClientWorldLoader.attachWorld(world, renderers);
        if (from != null) {
            loadedInto.put(from, world);
        }
    }
    
    /**
     * Fills the new level with the remembered chunks, so that there is something to see at once.
     * The server's position packet and chunks overwrite this guess.
     */
    public static void onEnteredDimension() {
        reattachKeptWorld();
        
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        End arrival = expectedArrival;
        if (arrival == null || level == null || player == null || level.dimension() != arrival.dim()) {
            return;
        }
        var view = getView(arrival);
        if (view == null) {
            return;
        }
        
        // An adopted world already has these chunks.
        if (!worldAdopted) {
            view.forEach(client.getConnection()::handleLevelChunkWithLight);
        }
        else {
            MyGameRenderer.vanillaTerrainSetupOverride = 1;
        }
        
        prefilled.clear();
        view.forEach(p -> prefilled.add(new ChunkPos(p.getX(), p.getZ())));
        prefilledLevel = level;
        prefillTicks = 0;
        
        
        Vec3 center = arrival.center();
        player.setPos(center.x, arrival.min().getY(), center.z);
        
        if (client.gui.screen() instanceof LevelLoadingScreen) {
            client.gui.setScreen(null);
        }
    }
    
    public static void onServerPosition() {
        positionReceived = true;
    }
    
    public static void onServerChunk(ClientLevel level, int x, int z) {
        if (level == prefilledLevel) {
            prefilled.remove(new ChunkPos(x, z));
        }
    }
    
    /** The server never unloads chunks that it has not sent, so leftover ones are dropped here. */
    private static void dropUnsentChunks(ClientLevel level) {
        if (prefilledLevel == null) {
            return;
        }
        if (level != prefilledLevel) {
            prefilledLevel = null;
        }
        else if (++prefillTicks > ARRIVAL_TIMEOUT_TICKS) {
            prefilled.forEach(level.getChunkSource()::drop);
            prefilledLevel = null;
        }
    }
    
    /** Must be called before vanilla replaces the level on a dimension change. */
    public static void onLeavingDimension(Holder<DimensionType> newType, ResourceKey<Level> newDim) {
        ClientLevel level = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        if (ImmPtlNetworkConfig.doesServerHaveImmPtl() || level == null || player == null) {
            return;
        }
        if (level.dimension() == newDim) {
            return;
        }
        
        worldAdopted = false;
        if (!IPGlobal.portalMemory) {
            departedFrom = null;
            expectedArrival = null;
            return;
        }
        
        openStorage();
        level.dimensionTypeRegistration().unwrapKey().ifPresent(k -> dimTypes.put(level.dimension(), k));
        newType.unwrapKey().ifPresent(k -> dimTypes.put(newDim, k));
        
        End from = player.isDeadOrDying() ? null : findEnd(level, player.blockPosition());
        departedFrom = from;
        // The server keeps the progress through a portal teleport and starts the cooldown.
        portalTime = from != null ? TELEPORT_TICKS : 0;
        portalCooldown = from != null ? PORTAL_COOLDOWN_TICKS : 0;
        barShown = false;
        arrivalTicks = 0;
        positionReceived = false;
        expectedArrival = null;
        
        if (from != null) {
            views.put(from, snapshot(level, from.min()));
            LOGGER.info("Remembered {} chunks around {}", views.get(from).size(), from);
            if (storage != null) {
                storage.saveView(from, views.get(from));
            }
            
            End other = links.get(from);
            if (other != null && other.dim() == newDim && getView(other) != null) {
                expectedArrival = other;
            }
        }
    }
    
    private static List<ClientboundLevelChunkWithLightPacket> snapshot(ClientLevel level, BlockPos center) {
        List<ClientboundLevelChunkWithLightPacket> result = new ArrayList<>();
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) {
            for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
                LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(
                    (center.getX() >> 4) + x, (center.getZ() >> 4) + z, ChunkStatus.FULL, false
                );
                if (chunk != null && !chunk.isEmpty()) {
                    result.add(new ClientboundLevelChunkWithLightPacket(
                        chunk, level.getChunkSource().getLightEngine(), null, null
                    ));
                }
            }
        }
        return result;
    }
    
    private static boolean isPortal(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.NETHER_PORTAL);
    }
    
    /** Known ends are checked first because their portal blocks are hidden. */
    private static @Nullable End findEnd(ClientLevel level, BlockPos near) {
        for (End end : links.keySet()) {
            if (end.dim() == level.dimension() && end.center().distanceToSqr(Vec3.atCenterOf(near)) < 16) {
                return end;
            }
        }
        
        for (BlockPos pos : BlockPos.betweenClosed(near.offset(-2, -2, -2), near.offset(2, 3, 2))) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.NETHER_PORTAL)) {
                continue;
            }
            Direction.Axis axis = state.getValue(BlockStateProperties.HORIZONTAL_AXIS);
            Direction right = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
            
            BlockPos min = pos.immutable();
            while (isPortal(level, min.below())) min = min.below();
            while (isPortal(level, min.relative(right.getOpposite()))) min = min.relative(right.getOpposite());
            
            int width = 1;
            while (isPortal(level, min.relative(right, width))) width++;
            int height = 1;
            while (isPortal(level, min.above(height))) height++;
            
            return new End(level.dimension(), min, axis, width, height);
        }
        return null;
    }
    
    private static boolean isFrameIntact(ClientLevel level, End end) {
        for (int w = 0; w < end.width(); w++) {
            if (!level.getBlockState(end.at(w, -1)).is(Blocks.OBSIDIAN)) return false;
            if (!level.getBlockState(end.at(w, end.height())).is(Blocks.OBSIDIAN)) return false;
        }
        for (int h = 0; h < end.height(); h++) {
            if (!level.getBlockState(end.at(-1, h)).is(Blocks.OBSIDIAN)) return false;
            if (!level.getBlockState(end.at(end.width(), h)).is(Blocks.OBSIDIAN)) return false;
        }
        return true;
    }
    
    /**
     * Only the client's blocks change, so the server still teleports the player.
     * The known shape flag stops neighbor updates from affecting the frame.
     */
    private static void hidePortalBlocks(ClientLevel level, End end) {
        for (int w = 0; w < end.width(); w++) {
            for (int h = 0; h < end.height(); h++) {
                if (isPortal(level, end.at(w, h))) {
                    level.setBlock(end.at(w, h), Blocks.AIR.defaultBlockState(), 18);
                }
            }
        }
    }
    
    private static void tick() {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (ImmPtlNetworkConfig.doesServerHaveImmPtl() || level == null || player == null) {
            return;
        }
        
        openStorage();
        dropUnsentChunks(level);
        
        if (!IPGlobal.portalMemory) {
            removeViews(level, player);
            return;
        }
        
        if (departedFrom != null) {
            completeLink(level, player);
        }
        
        for (var entry : List.copyOf(links.entrySet())) {
            End here = entry.getKey();
            End there = entry.getValue();
            if (here.dim() != level.dimension() || getView(there) == null) {
                continue;
            }
            if (level.getChunkSource().getChunk(
                here.min().getX() >> 4, here.min().getZ() >> 4, ChunkStatus.FULL, false
            ) == null) {
                continue;
            }
            
            if (!isFrameIntact(level, here)) {
                links.remove(here);
                saveIndex();
                List<Portal> old = spawned.remove(here);
                if (old != null) {
                    old.forEach(p -> level.removeEntity(p.getId(), Portal.RemovalReason.DISCARDED));
                }
                continue;
            }
            
            loadView(there);
            hidePortalBlocks(level, here);
            
            List<Portal> portals = spawned.get(here);
            if (portals == null || portals.stream().anyMatch(Portal::isRemoved)) {
                spawned.put(here, List.of(spawn(level, here, there, 1), spawn(level, here, there, -1)));
            }
        }
        
        showTeleportProgress(level, player);
        updateViewOpacity(level, player);
    }
    
    /** Removes the views and restores the hidden portal blocks. The saved memory is kept. */
    private static void removeViews(ClientLevel level, LocalPlayer player) {
        departedFrom = null;
        portalTime = 0;
        portalCooldown = 0;
        if (barShown) {
            player.sendOverlayMessage(Component.empty());
            barShown = false;
        }
        
        spawned.forEach((end, portals) -> {
            if (end.dim() != level.dimension()) return;
            portals.forEach(p -> level.removeEntity(p.getId(), Portal.RemovalReason.DISCARDED));
            if (isFrameIntact(level, end)) {
                restorePortalBlocks(level, end);
            }
        });
        spawned.clear();
    }
    
    private static void restorePortalBlocks(ClientLevel level, End end) {
        BlockState state = Blocks.NETHER_PORTAL.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, end.axis());
        for (int w = 0; w < end.width(); w++) {
            for (int h = 0; h < end.height(); h++) {
                if (level.getBlockState(end.at(w, h)).isAir()) {
                    level.setBlock(end.at(w, h), state, 18);
                }
            }
        }
    }
    
    /** The view returns as the teleport gets closer, which hides the change of dimension. */
    private static void updateViewOpacity(ClientLevel level, LocalPlayer player) {
        float progress = portalCooldown > 0 ? 0 : (float) portalTime / TELEPORT_TICKS;
        AABB box = player.getBoundingBox().deflate(1.0E-5);
        spawned.forEach((end, portals) -> {
            boolean inside = end.dim() == level.dimension() && end.blockArea().intersects(box);
            portals.forEach(p -> p.minViewOpacity = inside ? progress : 0);
        });
    }
    
    /** The hidden portal blocks give no vanilla effect, so the progress is shown above the hotbar. */
    private static void showTeleportProgress(ClientLevel level, LocalPlayer player) {
        AABB box = player.getBoundingBox().deflate(1.0E-5);
        boolean inRemembered = spawned.keySet().stream().anyMatch(
            end -> end.dim() == level.dimension() && end.blockArea().intersects(box)
        );
        // The server's progress is shared by all portals, including ones without a remembered view.
        boolean inside = inRemembered ||
            BlockPos.betweenClosedStream(box).anyMatch(pos -> isPortal(level, pos));
        
        if (portalCooldown > 0) {
            // The position is only a guess until the server sends it.
            portalCooldown = inside || !positionReceived ? PORTAL_COOLDOWN_TICKS : portalCooldown - 1;
        }
        
        if (player.getAbilities().invulnerable) {
            portalTime = 0;
        }
        else if (inside && portalCooldown == 0) {
            portalTime = Math.min(TELEPORT_TICKS, portalTime + 1);
        }
        else {
            portalTime = Math.max(0, portalTime - PROGRESS_DECAY);
        }
        
        // A draining bar stays visible, because re-entering continues from it.
        if (portalCooldown == 0 && portalTime > 0 && (inRemembered || barShown)) {
            int filled = portalTime * BAR_LENGTH / TELEPORT_TICKS;
            String bar = "|".repeat(filled) + "\u00a78" + "|".repeat(BAR_LENGTH - filled);
            player.sendOverlayMessage(Component.translatableWithFallback(
                "imm_ptl.portal_memory.teleporting", "Teleporting %s", "\u00a7d" + bar
            ));
            barShown = true;
        }
        else if (barShown) {
            player.sendOverlayMessage(Component.empty());
            barShown = false;
        }
    }
    
    private static void completeLink(ClientLevel level, LocalPlayer player) {
        if (++arrivalTicks > ARRIVAL_TIMEOUT_TICKS) {
            departedFrom = null;
            return;
        }
        if (!positionReceived || level.dimension() == departedFrom.dim()) {
            return;
        }
        
        End arrived = findEnd(level, player.blockPosition());
        if (arrived != null) {
            links.put(arrived, departedFrom);
            links.put(departedFrom, arrived);
            saveIndex();
            LOGGER.info("Linked portals {} and {}", departedFrom, arrived);
            departedFrom = null;
        }
    }
    
    /** Feeds the remembered chunks into the other dimension's client level. */
    private static void loadView(End there) {
        ClientWorldLoader.dimIdToDimTypeId = new HashMap<>(dimTypes);
        ClientLevel world = ClientWorldLoader.getWorld(there.dim());
        if (loadedInto.get(there) == world) {
            return;
        }
        loadedInto.put(there, world);
        
        var connection = Minecraft.getInstance().getConnection();
        ClientWorldLoader.withSwitchedWorld(world, () -> {
            views.get(there).forEach(connection::handleLevelChunkWithLight);
            hidePortalBlocks(world, there);
        });
    }
    
    /** The side is 1 or -1, giving one portal for each face. */
    private static Portal spawn(ClientLevel level, End here, End there, int side) {
        Portal portal = Portal.ENTITY_TYPE.create(level, EntitySpawnReason.LOAD);
        portal.setId(nextEntityId--);
        portal.setOriginPos(here.center());
        portal.setOrientationAndSize(
            Vec3.atLowerCornerOf(here.right().getUnitVec3i()).scale(side), new Vec3(0, 1, 0),
            here.width(), here.height()
        );
        portal.setDestinationDimension(there.dim());
        portal.setDestination(there.center());
        
        // Vanilla turns the player by 90 degrees of yaw when the two axes differ.
        if (here.axis() != there.axis()) {
            portal.setRotation(DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), -90));
        }
        
        // The server does not know this portal, so the client must never teleport through it.
        portal.setTeleportable(false);
        portal.viewFadeDistance = VIEW_FADE_DISTANCE;
        portal.minViewOpacity = 0;
        level.addEntity(portal);
        return portal;
    }
}
