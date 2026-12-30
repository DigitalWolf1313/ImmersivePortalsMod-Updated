package qouteall.imm_ptl.core.mixin.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.PortalMobViews;
import qouteall.imm_ptl.core.ducks.IEServerChunkCache;

@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache implements IEServerChunkCache {
    @Shadow
    @Final
    private DistanceManager distanceManager;
    
    @Shadow
    @Final
    private ServerLevel level;
    
    @ModifyExpressionValue(
        method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/DistanceManager;getNaturalSpawnChunkCount()I"
        )
    )
    private int ip_countViewedSpawningChunks(int original) {
        if (level.players().isEmpty()) {
            return original;
        }
        
        int extra = 0;
        for (LongIterator it = PortalMobViews.getViewedChunks(level).iterator(); it.hasNext(); ) {
            // Vanilla already counts the chunks that are near a player.
            if (!distanceManager.hasPlayersNearby(it.nextLong()).toBoolean(true)) {
                extra++;
            }
        }
        return original + extra;
    }
    
    @Override
    public DistanceManager ip_getDistanceManager() {
        return distanceManager;
    }
}
