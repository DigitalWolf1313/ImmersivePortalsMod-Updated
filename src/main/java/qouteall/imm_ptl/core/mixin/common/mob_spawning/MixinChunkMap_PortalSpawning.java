package qouteall.imm_ptl.core.mixin.common.mob_spawning;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.PortalMobViews;

import java.util.ArrayList;
import java.util.List;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap_PortalSpawning {
    @Shadow
    @Final
    private ServerLevel level;
    
    @Shadow
    protected abstract ChunkHolder getVisibleChunkIfPresent(long chunkPos);
    
    @Inject(method = "collectSpawningChunks", at = @At("TAIL"))
    private void ip_collectViewedSpawningChunks(List<LevelChunk> output, CallbackInfo ci) {
        // Vanilla spawning needs a player in the dimension.
        if (level.players().isEmpty()) {
            return;
        }
        
        LongOpenHashSet viewedChunks = PortalMobViews.getViewedChunks(level);
        if (viewedChunks.isEmpty()) {
            return;
        }
        
        for (LevelChunk chunk : output) {
            viewedChunks.remove(chunk.getPos().pack());
        }
        
        List<ServerPlayer> players = level.getServer().getPlayerList().getPlayers();
        for (LongIterator it = viewedChunks.iterator(); it.hasNext(); ) {
            ChunkHolder holder = getVisibleChunkIfPresent(it.nextLong());
            LevelChunk chunk = holder == null ? null : holder.getTickingChunk();
            if (chunk == null) {
                continue;
            }
            
            ChunkPos pos = chunk.getPos();
            if (players.stream().anyMatch(p -> PortalMobViews.isCloseEnoughForSpawning(p, level, pos))) {
                output.add(chunk);
            }
        }
    }
    
    // The local mob cap rejects every chunk that has no player nearby.
    @ModifyReturnValue(method = "getPlayersCloseForSpawning", at = @At("RETURN"))
    private List<ServerPlayer> ip_addViewingPlayers(List<ServerPlayer> original, ChunkPos pos) {
        List<ServerPlayer> result = null;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (!original.contains(player) &&
                PortalMobViews.isCloseEnoughForSpawning(player, level, pos)
            ) {
                if (result == null) {
                    result = new ArrayList<>(original);
                }
                result.add(player);
            }
        }
        return result == null ? original : result;
    }
}
