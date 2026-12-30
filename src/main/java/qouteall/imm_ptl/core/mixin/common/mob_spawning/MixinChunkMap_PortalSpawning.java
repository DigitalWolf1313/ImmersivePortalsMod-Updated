package qouteall.imm_ptl.core.mixin.common.mob_spawning;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.PortalMobViews;

import java.util.ArrayList;
import java.util.List;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap_PortalSpawning {
    @Shadow
    @Final
    private ServerLevel level;
    
    // Vanilla spawns in the ticking chunks for which this returns true.
    @ModifyReturnValue(method = "anyPlayerCloseEnoughForSpawning", at = @At("RETURN"))
    private boolean ip_isCloseToPortalView(boolean original, ChunkPos pos) {
        // Vanilla spawning needs a player in the dimension.
        if (original || level.players().isEmpty()) {
            return original;
        }
        
        return level.getServer().getPlayerList().getPlayers().stream()
            .anyMatch(p -> PortalMobViews.isCloseEnoughForSpawning(p, level, pos));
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
