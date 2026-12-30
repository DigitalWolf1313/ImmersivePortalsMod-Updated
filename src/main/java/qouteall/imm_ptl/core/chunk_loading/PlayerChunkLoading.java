package qouteall.imm_ptl.core.chunk_loading;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-player chunk-loading related info.
 * Sends chunks with one vanilla {@link PlayerChunkSender} per dimension.
 */
public class PlayerChunkLoading {
    
    // These are set while a per-dimension sender is sending.
    private static @Nullable ServerLevel sendingLevel;
    private static @Nullable ChunkPos sendingCenter;
    
    /**
     * Gets cleared in {@link ImmPtlChunkTracking#updateForPlayer(ServerPlayer)} and re-calculated
     */
    public final Set<ResourceKey<Level>> visibleDimensions = new ObjectOpenHashSet<>();
    
    /**
     * Per-player chunk loaders. Added and removed via the API.
     */
    public final ArrayList<ChunkLoader> additionalChunkLoaders = new ArrayList<>();
    
    private final Object2ObjectLinkedOpenHashMap<ResourceKey<Level>, PlayerChunkSender> senders =
        new Object2ObjectLinkedOpenHashMap<>();
    
    // The client acknowledges batches in the order they were sent, so no dimension id is needed.
    private final ArrayDeque<PlayerChunkSender> unacknowledgedSenders = new ArrayDeque<>();
    
    // Other dimensions send the chunks nearest to these positions first.
    public final Map<ResourceKey<Level>, ChunkPos> sendCenters = new HashMap<>();
    
    public int loadedChunks = 0;
    
    public final Set<PortalMobViews.View> mobViews = new ObjectOpenHashSet<>();
    
    // These describe the last chunk tracking update.
    public int lastUpdateGeneration = -1;
    public long lastUpdateChunkPos = 0;
    public ResourceKey<Level> lastUpdateDimension = null;
    
    // normally chunk loading will update following to an interval
    // but if this is true, it will immediately update next tick
    public boolean shouldUpdateImmediately = false;
    
    public PerformanceLevel performanceLevel = PerformanceLevel.bad;
    
    private final boolean isMemoryConnection;
    
    public PlayerChunkLoading(boolean isMemoryConnection) {
        this.isMemoryConnection = isMemoryConnection;
    }
    
    public PlayerChunkSender getSender(ResourceKey<Level> dimension) {
        return senders.computeIfAbsent(dimension, k -> new PlayerChunkSender(isMemoryConnection));
    }
    
    public void removeSender(ResourceKey<Level> dimension) {
        senders.remove(dimension);
    }
    
    /**
     * Sends at most one batch, so all dimensions together keep the pace of one vanilla sender.
     * The dimensions take turns, unless one is asked to go first.
     */
    public void doChunkSending(ServerPlayer player, @Nullable ResourceKey<Level> firstDimension) {
        if (firstDimension != null && senders.containsKey(firstDimension)) {
            senders.getAndMoveToFirst(firstDimension);
        }
        
        MinecraftServer server = player.level().getServer();
        for (ResourceKey<Level> dimension : List.copyOf(senders.keySet())) {
            ServerLevel level = server.getLevel(dimension);
            if (level == null) {
                continue;
            }
            
            PlayerChunkSender sender = senders.get(dimension);
            int oldBatchNum = unacknowledgedSenders.size();
            sendingLevel = level;
            sendingCenter = level == player.level() ?
                player.chunkPosition() :
                sendCenters.getOrDefault(dimension, player.chunkPosition());
            try {
                PacketRedirection.withForceRedirect(level, () -> sender.sendNextChunks(player));
            }
            finally {
                sendingLevel = null;
                sendingCenter = null;
            }
            
            if (unacknowledgedSenders.size() > oldBatchNum) {
                senders.getAndMoveToLast(dimension);
                return;
            }
        }
    }
    
    public static @Nullable ServerLevel getSendingLevel() {
        return sendingLevel;
    }
    
    public static @Nullable ChunkPos getSendingCenter() {
        return sendingCenter;
    }
    
    public void onBatchStart(PlayerChunkSender sender) {
        unacknowledgedSenders.add(sender);
    }
    
    public @Nullable PlayerChunkSender pollAcknowledgedSender() {
        return unacknowledgedSenders.poll();
    }
}
