package qouteall.imm_ptl.core.mixin.common.other_sync;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;

@Mixin(WaypointTransmitter.class)
public interface MixinWaypointTransmitter {
    // The locator bar only gives block positions for chunks the receiver has.
    @ModifyReturnValue(method = "isChunkVisible", at = @At("RETURN"))
    private static boolean ip_isChunkVisible(boolean original, ChunkPos chunkPos, ServerPlayer receiver) {
        return original || ImmPtlChunkTracking.isPlayerWatchingChunk(
            receiver, receiver.level().dimension(), chunkPos.x(), chunkPos.z()
        );
    }
}
