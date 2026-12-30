package qouteall.imm_ptl.core.compat.mixin.sampphysics;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.samp.sampphysics.grid.PodGrid;
import dev.samp.sampphysics.grid.PodSync;
import dev.samp.sampphysics.pod.LivePod;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Pseudo
@Mixin(value = PodSync.class, remap = false)
public abstract class MixinSampPhysicsPodSync {
    @Shadow
    @Final
    private ServerLevel level;
    
    @WrapMethod(method = "tick")
    private void iPortals$redirectTick(PodGrid grid, Operation<Void> original) {
        PacketRedirection.withForceRedirect(level, () -> original.call(grid));
    }
    
    @WrapMethod(method = "removed")
    private void iPortals$redirectRemoved(LivePod pod, Operation<Void> original) {
        PacketRedirection.withForceRedirect(level, () -> original.call(pod));
    }
    
    @WrapOperation(
        method = {"tick", "followPlayers", "introduce"},
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;players()Ljava/util/List;"
        )
    )
    private List<ServerPlayer> iPortals$addPortalViewers(ServerLevel world, Operation<List<ServerPlayer>> original) {
        List<ServerPlayer> viewers = new ArrayList<>(original.call(world));
        for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
            if (player.level() != world
                && ImmPtlChunkTracking.getVisibleDimensions(player).contains(world.dimension())
            ) {
                viewers.add(player);
            }
        }
        return viewers;
    }
    
    @WrapOperation(
        method = "removed",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getPlayerByUUID(Ljava/util/UUID;)Lnet/minecraft/world/entity/player/Player;"
        )
    )
    private Player iPortals$findViewer(ServerLevel world, UUID id, Operation<Player> original) {
        return world.getServer().getPlayerList().getPlayer(id);
    }
    
    @ModifyReturnValue(method = "inRange", at = @At("RETURN"))
    private boolean iPortals$seesThroughPortal(boolean inRange, Player viewer, Vector3dc at) {
        if (inRange && viewer.level() == level) {
            return true;
        }
        
        return viewer instanceof ServerPlayer player && ImmPtlChunkTracking.isPlayerWatchingChunk(
            player, level.dimension(),
            SectionPos.blockToSectionCoord(at.x()), SectionPos.blockToSectionCoord(at.z())
        );
    }
}
