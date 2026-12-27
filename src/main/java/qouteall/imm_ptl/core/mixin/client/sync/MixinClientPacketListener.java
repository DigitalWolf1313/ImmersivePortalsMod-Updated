package qouteall.imm_ptl.core.mixin.client.sync;

import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.core.Holder;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveMinecartPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.ducks.IEClientPlayNetworkHandler;
import net.minecraft.world.entity.PositionMoveRotation;
import qouteall.imm_ptl.core.ducks.IEPlayerPositionLookS2CPacket;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.portal_memory.ClientPortalMemory;
import qouteall.imm_ptl.core.teleportation.ClientEntityPortalHandoff;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.CountDownInt;

import java.util.Map;
import java.util.UUID;

@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListener implements IEClientPlayNetworkHandler {
    private static final String AFTER_THREAD_CHECK_TARGET =
        "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";
    
    private static CountDownInt LOG_LIMIT = new CountDownInt(20);
    
    @Shadow
    private ClientLevel level;
    
    @Shadow
    private ClientLevel.ClientLevelData levelData;
    
    @Shadow
    private int serverSimulationDistance;
    
    @Mutable
    @Shadow
    @Final
    private Map<UUID, PlayerInfo> playerInfoMap;
    
    @Shadow
    public abstract void handleSetEntityPassengersPacket(ClientboundSetPassengersPacket entityPassengersSetS2CPacket_1);
    
    @Shadow
    protected abstract void applyLightData(
        int x, int z, ClientboundLightUpdatePacketData data, boolean update
    );
    
    @Shadow
    @Final
    private static Logger LOGGER;
    
    @Shadow
    public abstract RegistryAccess.Frozen registryAccess();
    
    @Shadow
    protected abstract void enableChunkLight(LevelChunk chunk, int x, int z);
    
    @Override
    public void ip_setWorld(ClientLevel world) {
        this.level = world;
    }
    
    // The debug renderers also run for portal views, which show the entities of another level.
    @ModifyArg(
        method = "createDebugValueAccess",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientDebugSubscriber;createDebugValueAccess(Lnet/minecraft/world/level/Level;)Lnet/minecraft/util/debug/DebugValueAccess;"
        )
    )
    private Level ip_useRenderedLevelForDebugValues(Level packetListenerLevel) {
        return Minecraft.getInstance().level;
    }
    
    // Vanilla's removal lambda still runs for every entity that is not being handed through a portal.
    @WrapOperation(
        method = "handleRemoveEntities",
        at = @At(
            value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/IntList;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V",
            remap = false
        )
    )
    private void ip_deferTeleportingEntityRemoval(IntList entityIds, IntConsumer removal, Operation<Void> original) {
        original.call(entityIds, (IntConsumer) entityId -> {
            if (!ClientEntityPortalHandoff.deferSourceEntityRemoval(level, entityId)) {
                removal.accept(entityId);
            }
        });
    }
    
    @Inject(method = "handleMoveEntity", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferMove(ClientboundMoveEntityPacket packet, CallbackInfo ci) {
        Entity entity = packet.getEntity(level);
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(method = "handleTeleportEntity", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferTeleport(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        Entity entity = level.getEntity(packet.id());
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(method = "handleEntityPositionSync", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferPositionSync(ClientboundEntityPositionSyncPacket packet, CallbackInfo ci) {
        Entity entity = level.getEntity(packet.id());
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(method = "handleMinecartAlongTrack", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferMinecartMove(ClientboundMoveMinecartPacket packet, CallbackInfo ci) {
        Entity entity = packet.getEntity(level);
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(method = "handleSetEntityMotion", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        Entity entity = level.getEntity(packet.id());
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(method = "handleRotateMob", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER), cancellable = true)
    private void ip_deferHeadRotation(ClientboundRotateHeadPacket packet, CallbackInfo ci) {
        Entity entity = packet.getEntity(level);
        if (entity != null && ClientEntityPortalHandoff.deferEntityMovementPacket(entity, packet)) ci.cancel();
    }
    
    @Inject(
        method = "<init>",
        at = @At("RETURN")
    )
    private void onInit(
        Minecraft minecraft, Connection connection, CommonListenerCookie commonListenerCookie, CallbackInfo ci
    ) {
        isReProcessingPassengerPacket = false;
    }
    
    @Inject(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onProcessingPositionPacket(
        ClientboundPlayerPositionPacket packet,
        CallbackInfo ci
    ) {
        if (!ImmPtlNetworkConfig.doesServerHaveImmPtl()) {
            return;
        }
        
        LocalPlayer player = Minecraft.getInstance().player;
        assert player != null;
        ResourceKey<Level> packetDim =
            ((IEPlayerPositionLookS2CPacket) (Object) packet).ip_getPlayerDimension();
        Level playerWorld = player.level();
        
        if (packetDim != playerWorld.dimension()) {
            LOGGER.info(
                "[ImmPtl] Client accepted position packet in another dimension. Packet: {} {} {} {}. Player: {} {} {} {}",
                packetDim.identifier(), packet.change().position().x, packet.change().position().y, packet.change().position().z,
                playerWorld.dimension().identifier(), player.getX(), player.getY(), player.getZ()
            );
            
            ClientTeleportationManager.forceTeleportPlayer(
                packetDim,
                PositionMoveRotation.calculateAbsolute(
                    PositionMoveRotation.of(player), packet.change(), packet.relatives()
                ).position()
            );

//            ClientTeleportationManager.disableTeleportFor(2);
        }
        
        LOGGER.info(
            "[ImmPtl] Client accepted position packet {} {} {} {}",
            packetDim.identifier(), packet.change().position().x, packet.change().position().y, packet.change().position().z
        );
    }
    
    // Some proxies change the player's dimension with a new login packet instead of a respawn packet.
    @Inject(method = "handleLogin", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER))
    private void ip_rememberPortalViewOnLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPortalMemory.onLeavingDimension(
            packet.commonPlayerSpawnInfo().dimensionType(), packet.commonPlayerSpawnInfo().dimension()
        );
    }
    
    @Inject(method = "handleConfigurationStart", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER))
    private void ip_rememberPortalViewOnReconfiguration(
        ClientboundStartConfigurationPacket packet, CallbackInfo ci
    ) {
        ClientPortalMemory.onReconfiguration(((ClientPacketListener) (Object) this).getConnection());
    }
    
    // NeoForge calls its own overload, which also takes the two dimensions.
    @Inject(
        method = "handleLogin",
        at = {
            @At(
                value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;startWaitingForNewLevel(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;)V"
            ),
            @At(
                value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;startWaitingForNewLevel(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;)V"
            )
        }
    )
    private void ip_useMemoryAfterReconfiguration(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPortalMemory.onLoginAfterReconfiguration(
            ((ClientPacketListener) (Object) this).getConnection(),
            packet.commonPlayerSpawnInfo().dimensionType(), packet.commonPlayerSpawnInfo().dimension()
        );
    }
    
    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void ip_prefillFromMemoryOnLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPortalMemory.onEnteredDimension();
    }
    
    @Inject(method = "handleRespawn", at = @At(value = "INVOKE", target = AFTER_THREAD_CHECK_TARGET, shift = At.Shift.AFTER))
    private void ip_rememberPortalView(
        ClientboundRespawnPacket packet, CallbackInfo ci
    ) {
        ClientPortalMemory.onLeavingDimension(
            packet.commonPlayerSpawnInfo().dimensionType(), packet.commonPlayerSpawnInfo().dimension()
        );
    }
    
    // Vanilla creates the player in the level field, so the field is replaced too.
    @WrapOperation(
        method = "handleRespawn",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;)V"
        )
    )
    private void ip_useRememberedWorld(Minecraft minecraft, ClientLevel fresh, Operation<Void> original) {
        ClientLevel world = ClientPortalMemory.adoptRememberedWorld(fresh);
        if (world != fresh) {
            level = world;
            levelData = world.getLevelData();
            world.setServerSimulationDistance(serverSimulationDistance);
        }
        
        // Iris destroys all pipelines on a dimension change, which would reload the shaders on every portal use.
        IrisInterface.keepPipelines =
            IPGlobal.portalMemory && !ImmPtlNetworkConfig.doesServerHaveImmPtl();
        try {
            original.call(minecraft, world);
        }
        finally {
            IrisInterface.keepPipelines = false;
        }
    }
    
    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void ip_prefillFromMemory(
        ClientboundRespawnPacket packet, CallbackInfo ci
    ) {
        ClientPortalMemory.onEnteredDimension();
    }
    
    // This is optional because the screen is also closed after the respawn is handled.
    @WrapOperation(
        method = "startWaitingForNewLevel*",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V"
        ),
        require = 0
    )
    private void ip_skipLoadingScreen(
        Minecraft minecraft, Screen screen, Operation<Void> original
    ) {
        if (!ClientPortalMemory.shouldSkipLoadingScreen()) {
            original.call(minecraft, screen);
        }
    }
    
    @ModifyArg(
        method = "handleSetTime",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/ClientClockManager;handleUpdates(JLjava/util/Map;)V"
        ),
        index = 1
    )
    private Map<Holder<WorldClock>, ClockNetworkState> ip_keepClocksOfOtherDimensions(
        Map<Holder<WorldClock>, ClockNetworkState> updates,
        @Local(argsOnly = true) ClientboundSetTimePacket packet
    ) {
        return ClientPortalMemory.filterClockUpdates(level, packet.gameTime(), updates);
    }
    
    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void ip_onServerPosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        ClientPortalMemory.onServerPosition();
    }
    
    private boolean isReProcessingPassengerPacket;
    
    @Inject(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleSetEntityPassengersPacket(Lnet/minecraft/network/protocol/game/ClientboundSetPassengersPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void onOnEntityPassengersSet(
        ClientboundSetPassengersPacket entityPassengersSetS2CPacket_1,
        CallbackInfo ci
    ) {
        Entity entity_1 = this.level.getEntity(entityPassengersSetS2CPacket_1.getVehicle());
        if (entity_1 == null) {
            if (!isReProcessingPassengerPacket) {
                Helper.log("Re-processed riding packet");
                IPGlobal.CLIENT_TASK_LIST.addTask(() -> {
                    isReProcessingPassengerPacket = true;
                    handleSetEntityPassengersPacket(entityPassengersSetS2CPacket_1);
                    isReProcessingPassengerPacket = false;
                    return true;
                });
                ci.cancel();
            }
        }
    }
    
    // for debug
    @Redirect(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleSetEntityData(Lnet/minecraft/network/protocol/game/ClientboundSetEntityDataPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;"
        )
    )
    private Entity redirectGetEntityById(ClientLevel clientWorld, int id) {
        Entity entity = clientWorld.getEntity(id);
        if (entity == null) {
            if (LOG_LIMIT.tryDecrement()) {
                LOGGER.warn("missing entity for data tracking {} {}", clientWorld, id);
            }
        }
        return entity;
    }
    
    // make sure that the game time is synchronized for all dimensions
    @Inject(
        method = "handleSetTime",
        at = @At("RETURN")
    )
    private void onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        if (ClientWorldLoader.getIsInitialized()) {
            ClientLevel currentWorld = Minecraft.getInstance().level;
            for (ClientLevel clientWorld : ClientWorldLoader.getClientWorlds()) {
                if (clientWorld != currentWorld) {
                    clientWorld.setTimeFromServer(packet.gameTime());
                }
            }
        }
    }
    
    /**
     * Vanilla has a block change acknowledge system.
     * All player actions that involve block change has a sequence number.
     * The server will send acknowledge packet to client every tick to tell that the server acknowledged the action.
     * In the client, each dimension has a {@link BlockStatePredictionHandler}.
     * When the player is performing action, it will start prediction and all client-side block changes will be enqueued with sequence number.
     * When the server send acknowledge packet, the client will apply and dequeue the block changes with sequence number smaller or equal than the acknowledgement sequence number.
     * When the server sends block update, the block state in the queue of block changes will get updated.
     * As ImmPtl has cross-dimensional block interaction, it needs to acknowledge all worlds.
     * In {@link MixinBlockStatePredictionHandler} the sequence number is kept sync across dimensions.
     */
    @Redirect(
        method = "handleBlockChangedAck",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;handleBlockChangedAck(I)V"
        )
    )
    private void redirectHandleBlockChangedAck(ClientLevel instance, int seqNumber) {
        // An ack can arrive after a level change, before the world loader is initialized again.
        if (!ClientWorldLoader.getIsInitialized()) {
            instance.handleBlockChangedAck(seqNumber);
            return;
        }
        
        for (ClientLevel clientWorld : ClientWorldLoader.getClientWorlds()) {
            clientWorld.handleBlockChangedAck(seqNumber);
        }
    }
    
    @Inject(
        method = "handleAddEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void onHandleAddEntity(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        if (ClientPortalMemory.keepExistingEntity(level, packet)) {
            ci.cancel();
            return;
        }
        
        int entityId = packet.getId();
        
        Entity existingEntity = level.getEntity(entityId);
        
        if (existingEntity != null && !existingEntity.getPassengers().isEmpty()) {
            LOGGER.warn("[ImmPtl] Entity already exists and has passengers when accepting add-entity packet. Ignoring. {} {}", existingEntity, packet);
            ci.cancel();
        }
    }
    
//    // It uses `this.level` which is not correct when switched (the lambda captures this)
//    // Make it capture level
//    @Inject(
//        method = "handleLevelChunkWithLight",
//        at = @At(
//            value = "INVOKE",
//            target = "Lnet/minecraft/client/multiplayer/ClientLevel;queueLightUpdate(Ljava/lang/Runnable;)V"
//        ),
//        cancellable = true
//    )
//    private void redirectQueueLightUpdate(
//        ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci
//    ) {
//        ClientLevel world = this.level;
//        int x = packet.getX();
//        int z = packet.getZ();
//        ClientboundLightUpdatePacketData lightData = packet.getLightData();
//        world.queueLightUpdate(() -> {
//            this.applyLightData(x, z, lightData);
//            LevelChunk levelChunk = world.getChunkSource().getChunk(x, z, false);
//            if (levelChunk != null) {
//                this.enableChunkLight(levelChunk, i, j);
//            }
//
//        });
//        ci.cancel();
//
//    }
    
    // for debugging
    @Inject(
        method = "handleLevelChunkWithLight",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onHandleLevelChunkWithLight(
        ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci
    ) {
        ClientPortalMemory.onServerChunk(level, packet.getX(), packet.getZ());
        
        if (IPGlobal.chunkPacketDebug) {
            LOGGER.info("Chunk Load Packet {} {} {}", level.dimension().identifier(), packet.getX(), packet.getZ());
        }
    }
    
    @Inject(
        method = {"handleLevelChunkWithLight", "handleBlockUpdate", "handleChunkBlocksUpdate"},
        at = @At("TAIL")
    )
    private void ip_hideLinkedPortalBlocks(CallbackInfo ci) {
        ClientPortalMemory.onServerBlocksApplied(level);
    }
    
    // for debugging
    @Inject(
        method = "handleForgetLevelChunk",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onHandleForgetLevelChunk(
        ClientboundForgetLevelChunkPacket packet, CallbackInfo ci
    ) {
        ClientPortalMemory.onServerUnload(level);
        
        if (IPGlobal.chunkPacketDebug) {
            LOGGER.info(
                "Chunk Unload Packet {} {} {}",
                level.dimension().identifier(), packet.pos().x(), packet.pos().z()
            );
        }
    }
}
