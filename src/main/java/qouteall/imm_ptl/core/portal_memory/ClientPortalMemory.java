package qouteall.imm_ptl.core.portal_memory;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.network.Connection;
import net.minecraft.client.multiplayer.ClientLevel;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationClient;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationServer;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import qouteall.imm_ptl.core.network.CompanionPayloads;
import qouteall.q_misc_util.platform.net.ClientPlayNetworking;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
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
    
    private record Arrival(ResourceKey<Level> dim, Vec3 pos) {}
    
    /** The end portals of the server companion. Their height is the size along z. */
    private static final Map<End, Arrival> endLinks = new HashMap<>();
    private static final Map<End, Portal> endSpawned = new HashMap<>();
    
    /** A clock as last seen in a dimension that uses it, with the game time of that world. */
    record KnownClock(long totalTicks, float rate, long gameTime, long millis) {}
    
    private static final Map<ResourceKey<WorldClock>, KnownClock> knownClocks = new HashMap<>();
    /** The level that has sent its own clock. */
    private static @Nullable ClientLevel clockLevel;
    /** Covers the delay of a dimension change and the jitter of the server. */
    private static final long GAME_TIME_TOLERANCE = 200;
    
    private record Departure(ClientLevel level, End from, List<ClientboundLevelChunkWithLightPacket> view) {}
    
    /**
     * The view taken when the server starts unloading chunks around a player in a portal.
     * Folia unloads the old world before it sends the dimension change.
     */
    private static @Nullable Departure departure;
    /** The kept world lost its chunks, so the remembered ones have to be loaded into it again. */
    private static boolean keptWorldUnloaded;
    
    private record Reconfiguration(
        Connection connection, ResourceKey<Level> dim,
        @Nullable ResourceKey<DimensionType> dimType, @Nullable End from
    ) {}
    
    /** Describes the world left for a reconfiguration, so it must survive the clearing on world exit. */
    private static @Nullable Reconfiguration reconfiguration;
    
    private static @Nullable End departedFrom;
    private static int arrivalTicks;
    private static int ticksSinceChange;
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
    
    /** The server companion sends live links, chunks and entities, so nothing is remembered. */
    private static boolean companion;
    
    public static boolean isCompanion() {
        return companion;
    }
    
    /** The dimension that the server companion has the player in, which lags behind the client after a crossing. */
    private static @Nullable ResourceKey<Level> serverDim;
    
    /**
     * Vanilla packets do not name their dimension, so the ones that change a world
     * are handled in the world that the server has the player in.
     * Returns false when the packet can be handled as usual.
     */
    public static boolean handleInServerWorld(Packet<?> packet, Runnable handle) {
        ClientLevel current = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        if (serverDim == null || current == null || player == null || current.dimension() == serverDim ||
            !changesWorld(packet, player.getId())
        ) {
            return false;
        }
        inRemoteWorld(serverDim, world -> handle.run());
        return true;
    }
    
    private static boolean changesWorld(Packet<?> packet, int playerId) {
        // The player's own entity is already in the new world.
        if (packet instanceof ClientboundSetEntityDataPacket p) return p.id() != playerId;
        if (packet instanceof ClientboundSetEntityMotionPacket p) return p.id() != playerId;
        if (packet instanceof ClientboundUpdateAttributesPacket p) return p.getEntityId() != playerId;
        
        return packet instanceof ClientboundLevelChunkWithLightPacket ||
            packet instanceof ClientboundForgetLevelChunkPacket ||
            packet instanceof ClientboundLightUpdatePacket ||
            packet instanceof ClientboundChunksBiomesPacket ||
            packet instanceof ClientboundBlockUpdatePacket ||
            packet instanceof ClientboundSectionBlocksUpdatePacket ||
            packet instanceof ClientboundBlockEntityDataPacket ||
            packet instanceof ClientboundBlockEventPacket ||
            packet instanceof ClientboundBlockDestructionPacket ||
            packet instanceof ClientboundBundlePacket ||
            packet instanceof ClientboundAddEntityPacket ||
            packet instanceof ClientboundRemoveEntitiesPacket ||
            packet instanceof ClientboundMoveEntityPacket ||
            packet instanceof ClientboundTeleportEntityPacket ||
            packet instanceof ClientboundEntityPositionSyncPacket ||
            packet instanceof ClientboundRotateHeadPacket ||
            packet instanceof ClientboundSetEquipmentPacket ||
            packet instanceof ClientboundSetPassengersPacket ||
            packet instanceof ClientboundEntityEventPacket ||
            packet instanceof ClientboundAnimatePacket ||
            packet instanceof ClientboundLevelEventPacket ||
            packet instanceof ClientboundLevelParticlesPacket ||
            packet instanceof ClientboundSoundPacket;
    }
    
    private static End toEnd(CompanionPayloads.End e) {
        dimTypes.put(e.dim(), e.dimType());
        return new End(e.dim(), e.min(), e.alongX() ? Direction.Axis.X : Direction.Axis.Z, e.width(), e.height());
    }
    
    private static void removeSpawned(End end) {
        List<Portal> old = spawned.remove(end);
        if (old != null) {
            old.forEach(p -> ((ClientLevel) p.level()).removeEntity(p.getId(), Portal.RemovalReason.DISCARDED));
        }
    }
    
    private static void onCompanionLinks(CompanionPayloads.Links payload) {
        if (!companion) {
            LOGGER.info("The server runs the server companion");
            companion = true;
            List.copyOf(spawned.keySet()).forEach(ClientPortalMemory::removeSpawned);
            links.clear();
            views.clear();
            departedFrom = null;
            expectedArrival = null;
        }
        Map<End, End> updated = new HashMap<>();
        payload.links().forEach(l -> updated.put(toEnd(l.from()), toEnd(l.to())));
        for (End end : List.copyOf(spawned.keySet())) {
            if (!java.util.Objects.equals(links.get(end), updated.get(end))) {
                if (!updated.containsKey(end)) {
                    restorePortalBlocks((ClientLevel) spawned.get(end).getFirst().level(), end);
                }
                removeSpawned(end);
            }
        }
        links.clear();
        links.putAll(updated);
    }
    
    private static void onCompanionEndLinks(CompanionPayloads.EndLinks payload) {
        Map<End, Arrival> updated = new HashMap<>();
        payload.links().forEach(l -> {
            End to = toEnd(l.to());
            updated.put(toEnd(l.from()), new Arrival(to.dim(), l.destination()));
        });
        for (End end : List.copyOf(endSpawned.keySet())) {
            if (java.util.Objects.equals(endLinks.get(end), updated.get(end))) {
                continue;
            }
            ClientLevel level = (ClientLevel) endSpawned.get(end).level();
            removeEndPortal(end);
            if (!updated.containsKey(end)) {
                restoreEndPortalBlocks(level, end);
            }
        }
        endLinks.clear();
        endLinks.putAll(updated);
    }
    
    private static void removeEndPortal(End end) {
        Portal old = endSpawned.remove(end);
        if (old != null) {
            ((ClientLevel) old.level()).removeEntity(old.getId(), Portal.RemovalReason.DISCARDED);
        }
    }
    
    private static void tickEndPortals(ClientLevel level, LocalPlayer player) {
        endLinks.forEach((here, arrival) -> {
            if (here.dim() != level.dimension() || !isLoaded(level, here.min()) ||
                !isLoaded(level, here.min().offset(here.width() - 1, 0, here.height() - 1))
            ) {
                return;
            }
            BlockState state = level.getBlockState(here.min());
            if (!state.is(Blocks.END_PORTAL) && !state.is(Blocks.LIGHT)) {
                removeEndPortal(here);
                return;
            }
            
            inRemoteWorld(arrival.dim(), world -> {});
            hideEndPortalBlocks(level, here);
            Portal portal = endSpawned.get(here);
            if (portal == null || portal.isRemoved()) {
                portal = spawnEndPortal(level, here, arrival);
                endSpawned.put(here, portal);
            }
            portal.setTeleportable(player.getVehicle() == null);
        });
    }
    
    private static Portal spawnEndPortal(ClientLevel level, End here, Arrival arrival) {
        Portal portal = Portal.ENTITY_TYPE.create(level, EntitySpawnReason.LOAD);
        portal.setId(nextEntityId--);
        // The height of the surface is the top of the vanilla end portal block.
        portal.setOriginPos(new Vec3(
            here.min().getX() + here.width() / 2.0, here.min().getY() + 0.75,
            here.min().getZ() + here.height() / 2.0
        ));
        portal.setOrientationAndSize(new Vec3(0, 0, 1), new Vec3(1, 0, 0), here.height(), here.width());
        portal.setDestinationDimension(arrival.dim());
        portal.setDestination(arrival.pos());
        // The server companion cannot apply interactions through end portals.
        portal.setInteractable(false);
        // A client that sinks into solid blocks under the portal would be pulled back by the server.
        portal.setCrossPortalCollisionEnabled(false);
        level.addEntity(portal);
        return portal;
    }
    
    private static void hideEndPortalBlocks(ClientLevel level, End end) {
        for (int x = 0; x < end.width(); x++) {
            for (int z = 0; z < end.height(); z++) {
                BlockPos pos = end.min().offset(x, 0, z);
                if (level.getBlockState(pos).is(Blocks.END_PORTAL)) {
                    hideBlock(level, pos);
                }
            }
        }
    }
    
    private static void restoreEndPortalBlocks(ClientLevel level, End end) {
        for (int x = 0; x < end.width(); x++) {
            for (int z = 0; z < end.height(); z++) {
                BlockPos pos = end.min().offset(x, 0, z);
                if (level.getBlockState(pos).is(Blocks.LIGHT)) {
                    level.setBlock(pos, Blocks.END_PORTAL.defaultBlockState(), 18);
                }
            }
        }
    }
    
    /** An invisible light block keeps the light that the portal block gives off. */
    private static void hideBlock(ClientLevel level, BlockPos pos) {
        int light = level.getBlockState(pos).getLightEmission();
        level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, light), 18);
    }
    
    /** Runs the action with the given dimension as the packet listener's world. */
    private static void inRemoteWorld(ResourceKey<Level> dim, Consumer<ClientLevel> action) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || current.dimension() == dim || !dimTypes.containsKey(dim)) {
            return;
        }
        ClientWorldLoader.dimIdToDimTypeId = new HashMap<>(dimTypes);
        ClientLevel world = ClientWorldLoader.getWorld(dim);
        ClientWorldLoader.withSwitchedWorld(world, () -> action.accept(world));
    }
    
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onCompanionRedirected(CompanionPayloads.Redirected payload) {
        Runnable handle = () -> ((Packet) payload.packet()).handle(Minecraft.getInstance().getConnection());
        ClientLevel current = Minecraft.getInstance().level;
        if (current != null && current.dimension() == payload.dim()) {
            handle.run();
        }
        else {
            inRemoteWorld(payload.dim(), world -> handle.run());
        }
    }
    
    /**
     * The server adds an entity again when its tracking changes hands.
     * Recreating the entity would snap its pose, so the existing one is kept.
     */
    public static boolean keepExistingEntity(ClientLevel level, ClientboundAddEntityPacket packet) {
        if (!companion) {
            return false;
        }
        Entity entity = level.getEntity(packet.getId());
        if (entity == null || !entity.getUUID().equals(packet.getUUID()) || entity.getType() != packet.getType()) {
            return false;
        }
        Vec3 pos = new Vec3(packet.getX(), packet.getY(), packet.getZ());
        entity.syncPacketPositionCodec(pos.x, pos.y, pos.z);
        entity.moveOrInterpolateTo(pos, packet.getYRot(), packet.getXRot());
        entity.lerpHeadTo(packet.getYHeadRot(), 3);
        return true;
    }
    
    /**
     * Wraps a packet that acts through portals, so that the server companion knows where to apply it.
     * Returns null when the packet needs no wrapping.
     */
    public static @Nullable Packet<?> wrapCompanionInteraction(Packet<?> packet) {
        if (!companion || !CompanionPayloads.Interact.supports(packet) ||
            packet instanceof ServerboundPlayerActionPacket action &&
                !BlockManipulationServer.isAttackingAction(action.getAction())
        ) {
            return null;
        }
        // An unknown portal leaves the path short, and then the server rejects the packet.
        List<CompanionPayloads.Step> path = new ArrayList<>();
        for (java.util.UUID id : BlockManipulationClient.remotePortalChain) {
            spawned.entrySet().stream()
                .filter(e -> e.getValue().stream().anyMatch(p -> p.getUUID().equals(id)))
                .findFirst()
                .ifPresent(e -> path.add(new CompanionPayloads.Step(e.getKey().dim(), e.getKey().min())));
        }
        return ClientPlayNetworking.createServerboundPacket(new CompanionPayloads.Interact(path, packet));
    }
    
    /** Returns false when the server does not run the server companion. */
    public static boolean sendCompanionTeleport(Portal portal, Vec3 newEyePos) {
        if (!companion) {
            return false;
        }
        spawned.forEach((end, portals) -> {
            if (portals.contains(portal)) {
                sendTeleport(end, newEyePos);
            }
        });
        endSpawned.forEach((end, endPortal) -> {
            if (endPortal == portal) {
                sendTeleport(end, newEyePos);
            }
        });
        return true;
    }
    
    private static void sendTeleport(End from, Vec3 newEyePos) {
        if (serverDim == null) {
            serverDim = from.dim();
        }
        Minecraft.getInstance().getConnection().send(ClientPlayNetworking.createServerboundPacket(
            new CompanionPayloads.Teleport(from.dim(), from.min(), newEyePos)
        ));
        LOGGER.info("Companion teleport from {}", from);
    }
    
    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(
            CompanionPayloads.Status.TYPE, (p, c) -> ImmPtlNetworkConfig.onCompanionStatus(p)
        );
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayloads.Links.TYPE, (p, c) -> onCompanionLinks(p));
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayloads.EndLinks.TYPE, (p, c) -> onCompanionEndLinks(p));
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayloads.Arrived.TYPE, (p, c) -> serverDim = p.dim());
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayloads.Redirected.TYPE, (p, c) -> onCompanionRedirected(p));
        
        IPGlobal.POST_CLIENT_TICK_EVENT.register(ClientPortalMemory::tick);
        
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            spawned.clear();
            endSpawned.clear();
            loadedInto.clear();
            clockLevel = null;
        });
        
        IPCGlobal.CLIENT_EXIT_EVENT.register(() -> {
            dimTypes.clear();
            links.clear();
            endLinks.clear();
            views.clear();
            knownClocks.clear();
            departedFrom = null;
            departure = null;
            expectedArrival = null;
            storage = null;
            storageOpened = false;
            prefilled.clear();
            prefilledLevel = null;
            portalTime = 0;
            portalCooldown = 0;
            barShown = false;
            companion = false;
            serverDim = null;
        });
    }
    
    private static void openStorage() {
        if (!storageOpened) {
            storageOpened = true;
            storage = PortalMemoryStorage.forCurrentServer();
            if (storage != null) {
                // The server companion sends the links, so saved ones must not be mixed in.
                if (!companion) {
                    storage.loadIndex(dimTypes, links);
                }
                storage.loadClocks(knownClocks);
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
            if (keptWorldUnloaded) {
                loadedInto.remove(from);
            }
            else {
                loadedInto.put(from, world);
            }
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
        
        // A repeated respawn keeps the level, which may already have chunks from the server.
        if (level != prefilledLevel) {
            // An adopted world already has these chunks.
            if (!worldAdopted) {
                view.forEach(client.getConnection()::handleLevelChunkWithLight);
            }
            else {
                MyGameRenderer.vanillaTerrainSetupOverride = 1;
            }
        
            prefilled.clear();
            view.forEach(p -> prefilled.add(new ChunkPos(p.x(), p.z())));
            prefilledLevel = level;
            prefillTicks = 0;
        }
        
        Vec3 center = arrival.center();
        player.setPos(center.x, arrival.min().getY(), center.z);
        
        if (client.gui.screen() instanceof LevelLoadingScreen || client.gui.screen() instanceof ServerReconfigScreen) {
            client.gui.setScreen(null);
        }
    }
    
    /**
     * The client has one set of clocks for all dimensions.
     * Some servers send each world's own time as every clock,
     * so the nether would replace the overworld clock with an unrelated time.
     * A clock that the current dimension does not use then keeps the value from its own dimension.
     */
    public static Map<Holder<WorldClock>, ClockNetworkState> filterClockUpdates(
        ClientLevel level, long gameTime, Map<Holder<WorldClock>, ClockNetworkState> updates
    ) {
        if (!IPGlobal.portalMemory || ImmPtlNetworkConfig.doesServerHaveImmPtl() ||
            level == null || updates.isEmpty()
        ) {
            return updates;
        }
        openStorage();
        
        var result = new HashMap<>(updates);
        long now = System.currentTimeMillis();
        Holder<WorldClock> own = level.dimensionType().defaultClock().orElse(null);
        if (own != null && updates.containsKey(own)) {
            ClockNetworkState state = updates.get(own);
            own.unwrapKey().ifPresent(k -> knownClocks.put(
                k, new KnownClock(state.totalTicks(), state.rate(), gameTime, now)
            ));
            clockLevel = level;
            saveClocks();
        }
        
        var registry = level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
        knownClocks.forEach((key, known) -> registry.get(key).ifPresent(clock -> {
            long elapsed = Math.max(0, now - known.millis()) / 50;
            long passed = gameTime - known.gameTime();
            // A server with one timeline for all worlds can be trusted, which includes time changes.
            boolean sameTimeline = passed >= -GAME_TIME_TOLERANCE && passed <= elapsed + GAME_TIME_TOLERANCE;
            if (clock.equals(own) || sameTimeline) {
                return;
            }
            long ticks = known.totalTicks() + (long) (elapsed * (double) known.rate());
            result.put(clock, new ClockNetworkState(ticks, 0, known.rate()));
        }));
        return result;
    }
    
    /** Refreshes the clock of the level being left, which has advanced since the server sent it. */
    private static void keepClock(ClientLevel level) {
        Holder<WorldClock> own = level.dimensionType().defaultClock().orElse(null);
        if (own == null || level != clockLevel) {
            return;
        }
        own.unwrapKey().ifPresent(key -> knownClocks.computeIfPresent(key, (k, known) -> new KnownClock(
            level.clockManager().getInstance(own).totalTicks(), known.rate(),
            level.getGameTime(), System.currentTimeMillis()
        )));
        saveClocks();
    }
    
    private static void saveClocks() {
        if (storage != null) {
            storage.saveClocks(knownClocks);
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
    
    /** Must be called before the chunk is dropped, so that the snapshot still contains it. */
    public static void onServerUnload(ClientLevel level) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!IPGlobal.portalMemory || ImmPtlNetworkConfig.doesServerHaveImmPtl() || companion || player == null ||
            level != Minecraft.getInstance().level || departure != null && departure.level() == level
        ) {
            return;
        }
        openStorage();
        End from = findEnd(level, player.blockPosition());
        if (from != null && from.blockArea().intersects(player.getBoundingBox())) {
            departure = new Departure(level, from, snapshot(level, from.min()));
        }
    }
    
    /** The unload was not a departure when the player walks out while their chunk stays loaded. */
    private static void discardStaleDeparture(ClientLevel level, LocalPlayer player) {
        if (departure != null && (departure.level() != level || isLoaded(level, player.blockPosition()) &&
            !departure.from().blockArea().intersects(player.getBoundingBox())
        )) {
            departure = null;
        }
    }
    
    private static boolean isLoaded(ClientLevel level, BlockPos pos) {
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }
    
    /** Must be called before vanilla replaces the level on a dimension change. */
    public static void onLeavingDimension(Holder<DimensionType> newType, ResourceKey<Level> newDim) {
        ClientLevel level = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        Departure early = departure;
        departure = null;
        serverDim = null;
        if (ImmPtlNetworkConfig.doesServerHaveImmPtl() || companion || level == null || player == null) {
            return;
        }
        if (level.dimension() == newDim) {
            // Some servers repeat the dimension right after a change, which still belongs to that arrival.
            // A later respawn or a death must not apply the arrival again.
            if (player.isDeadOrDying() || ticksSinceChange > ARRIVAL_TIMEOUT_TICKS) {
                expectedArrival = null;
            }
            worldAdopted = false;
            return;
        }
        
        if (!IPGlobal.portalMemory) {
            forgetArrival();
            return;
        }
        
        openStorage();
        level.dimensionTypeRegistration().unwrapKey().ifPresent(k -> dimTypes.put(level.dimension(), k));
        newType.unwrapKey().ifPresent(k -> dimTypes.put(newDim, k));
        keepClock(level);
        
        End from = rememberView(level, player, early);
        LOGGER.info(
            "Dimension change from {} to {}, departing portal: {}",
            level.dimension().identifier(), newDim.identifier(), from
        );
        enterDimension(from, newDim);
    }
    
    /** Must be called before vanilla unloads the level for a reconfiguration, which proxies may use. */
    public static void onReconfiguration(Connection connection) {
        ClientLevel level = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        Departure early = departure;
        departure = null;
        reconfiguration = null;
        if (ImmPtlNetworkConfig.doesServerHaveImmPtl() || companion || level == null || player == null) {
            return;
        }
        if (!IPGlobal.portalMemory) {
            forgetArrival();
            return;
        }
        
        openStorage();
        keepClock(level);
        End from = rememberView(level, player, early);
        LOGGER.info("Reconfiguration in {}, departing portal: {}", level.dimension().identifier(), from);
        reconfiguration = new Reconfiguration(
            connection, level.dimension(), level.dimensionTypeRegistration().unwrapKey().orElse(null), from
        );
    }
    
    /**
     * Handles the login that ends a reconfiguration.
     * Must be called after the player exists, which the server address and registries are read from,
     * and before vanilla opens the loading screen.
     */
    public static void onLoginAfterReconfiguration(
        Connection connection, Holder<DimensionType> newType, ResourceKey<Level> newDim
    ) {
        Reconfiguration left = reconfiguration;
        reconfiguration = null;
        if (left == null || left.connection() != connection || left.dim() == newDim) {
            return;
        }
        
        openStorage();
        if (left.dimType() != null) {
            dimTypes.put(left.dim(), left.dimType());
        }
        newType.unwrapKey().ifPresent(k -> dimTypes.put(newDim, k));
        enterDimension(left.from(), newDim);
    }
    
    /** Saves the view around the portal that the player is leaving through, and returns that portal. */
    private static @Nullable End rememberView(ClientLevel level, LocalPlayer player, @Nullable Departure early) {
        if (early != null && (early.level() != level || player.isDeadOrDying())) {
            early = null;
        }
        End from = early != null ? early.from() :
            player.isDeadOrDying() ? null : findEnd(level, player.blockPosition());
        keptWorldUnloaded = false;
        if (from == null) {
            return null;
        }
        
        List<ClientboundLevelChunkWithLightPacket> view = snapshot(level, from.min());
        if (early != null && early.view().size() > view.size()) {
            view = early.view();
            keptWorldUnloaded = true;
        }
        LOGGER.info("Remembered {} chunks around {}, unloaded early: {}", view.size(), from, keptWorldUnloaded);
        
        // An empty snapshot must not replace a view from an earlier visit.
        if (!view.isEmpty()) {
            views.put(from, view);
            if (storage != null) {
                storage.saveView(from, view);
            }
        }
        return from;
    }
    
    private static void forgetArrival() {
        departedFrom = null;
        expectedArrival = null;
        worldAdopted = false;
    }
    
    private static void enterDimension(@Nullable End from, ResourceKey<Level> newDim) {
        worldAdopted = false;
        departedFrom = from;
        // The server keeps the progress through a portal teleport and starts the cooldown.
        portalTime = from != null ? TELEPORT_TICKS : 0;
        portalCooldown = from != null ? PORTAL_COOLDOWN_TICKS : 0;
        barShown = false;
        arrivalTicks = 0;
        ticksSinceChange = 0;
        positionReceived = false;
        expectedArrival = null;
        
        if (from != null) {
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
    
    /** A frame can span several chunks, and an unloaded one would look like a broken frame. */
    private static boolean isFrameLoaded(ClientLevel level, End end) {
        for (int w = -1; w <= end.width(); w++) {
            if (!isLoaded(level, end.at(w, 0))) return false;
        }
        return true;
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
     * Hides the linked portal blocks as soon as the server sends them,
     * so that they are never rendered and never start the portal overlay.
     */
    public static void onServerBlocksApplied(ClientLevel level) {
        if (!companion) {
            return;
        }
        for (End end : links.keySet()) {
            if (end.dim() == level.dimension() && isPortal(level, end.at(0, 0))) {
                hidePortalBlocks(level, end);
            }
        }
        for (End end : endLinks.keySet()) {
            if (end.dim() == level.dimension() && level.getBlockState(end.min()).is(Blocks.END_PORTAL)) {
                hideEndPortalBlocks(level, end);
            }
        }
    }
    
    /**
     * Only the client's blocks change, so the server still teleports the player.
     * The known shape flag stops neighbor updates from affecting the frame.
     */
    private static void hidePortalBlocks(ClientLevel level, End end) {
        for (int w = 0; w < end.width(); w++) {
            for (int h = 0; h < end.height(); h++) {
                if (isPortal(level, end.at(w, h))) {
                    hideBlock(level, end.at(w, h));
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
        
        // The portal memory setting only controls remembered views, so companion views ignore it.
        if (!companion) {
            openStorage();
            ticksSinceChange++;
            dropUnsentChunks(level);
            discardStaleDeparture(level, player);
            
            if (!IPGlobal.portalMemory) {
                removeViews(level, player);
                return;
            }
        }
        
        if (companion) {
            tickEndPortals(level, player);
        }
        
        if (departedFrom != null) {
            completeLink(level, player);
        }
        
        for (var entry : List.copyOf(links.entrySet())) {
            End here = entry.getKey();
            End there = entry.getValue();
            if (here.dim() != level.dimension() || !companion && getView(there) == null) {
                continue;
            }
            if (!isFrameLoaded(level, here)) {
                continue;
            }
            
            if (!isFrameIntact(level, here)) {
                links.remove(here);
                if (!companion) {
                    saveIndex();
                }
                List<Portal> old = spawned.remove(here);
                if (old != null) {
                    old.forEach(p -> level.removeEntity(p.getId(), Portal.RemovalReason.DISCARDED));
                }
                continue;
            }
            
            if (companion) {
                inRemoteWorld(there.dim(), world -> {});
            }
            else {
                loadView(there);
            }
            hidePortalBlocks(level, here);
            
            List<Portal> portals = spawned.get(here);
            if (portals == null || portals.stream().anyMatch(Portal::isRemoved)) {
                spawned.put(here, List.of(spawn(level, here, there, 1), spawn(level, here, there, -1)));
            }
            if (companion) {
                spawned.get(here).forEach(p -> p.setTeleportable(player.getVehicle() == null));
            }
        }
        
        if (!companion) {
            showTeleportProgress(level, player);
            updateViewOpacity(level, player);
        }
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
                if (level.getBlockState(end.at(w, h)).is(Blocks.LIGHT)) {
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
        // Vanilla turns the same way in both directions, but companion portals must undo each other.
        if (here.axis() != there.axis()) {
            double angle = companion && here.axis() == Direction.Axis.Z ? 90 : -90;
            portal.setRotation(DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), angle));
        }
        
        // Without the server companion the server does not know this portal,
        // so the client must not teleport or interact through it.
        portal.setTeleportable(companion);
        portal.setInteractable(companion);
        if (!companion) {
            portal.viewFadeDistance = VIEW_FADE_DISTANCE;
            portal.minViewOpacity = 0;
        }
        level.addEntity(portal);
        return portal;
    }
}
