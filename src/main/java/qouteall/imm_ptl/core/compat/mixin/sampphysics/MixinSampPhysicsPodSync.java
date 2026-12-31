package qouteall.imm_ptl.core.compat.mixin.sampphysics;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.samp.sampphysics.grid.PodGrid;
import dev.samp.sampphysics.pod.LivePod;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Pseudo
@Mixin(targets = "dev.samp.sampphysics.grid.PodSync", remap = false)
public abstract class MixinSampPhysicsPodSync {
    @Unique
    private static ServerLevel iPortals$viewedLevel;
    
    @Unique
    private ServerLevel iPortals$level;
    
    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;)V", require = 0, at = @At("RETURN"))
    private void iPortals$onCreated(ServerLevel level, CallbackInfo ci) {
        iPortals$level = level;
    }
    
    @WrapMethod(method = "tick(Ldev/samp/sampphysics/grid/PodGrid;)V", require = 0)
    private void iPortals$redirectTick(PodGrid grid, Operation<Void> original) {
        if (iPortals$level == null) {
            original.call(grid);
            return;
        }
        try {
            PacketRedirection.withForceRedirect(iPortals$level, () -> original.call(grid));
        }
        finally {
            iPortals$viewedLevel = null;
        }
    }
    
    @WrapMethod(method = "removed(Ldev/samp/sampphysics/pod/LivePod;)V", require = 0)
    private void iPortals$redirectRemoved(LivePod pod, Operation<Void> original) {
        if (iPortals$level == null) {
            original.call(pod);
            return;
        }
        PacketRedirection.withForceRedirect(iPortals$level, () -> original.call(pod));
    }
    
    @WrapOperation(
        method = "tick",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;players()Ljava/util/List;"
        )
    )
    private static List<ServerPlayer> iPortals$startWithPortalViewers(
        ServerLevel world, Operation<List<ServerPlayer>> original
    ) {
        if (PacketRedirection.getForceRedirectDimension() == world.dimension()) {
            iPortals$viewedLevel = world;
        }
        return iPortals$withPortalViewers(world, original.call(world));
    }
    
    @WrapOperation(
        method = {"followPlayers", "introduce"},
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;players()Ljava/util/List;"
        )
    )
    private static List<ServerPlayer> iPortals$addPortalViewers(
        ServerLevel world, Operation<List<ServerPlayer>> original
    ) {
        return iPortals$withPortalViewers(world, original.call(world));
    }
    
    @Unique
    private static List<ServerPlayer> iPortals$withPortalViewers(ServerLevel world, List<ServerPlayer> players) {
        if (iPortals$viewedLevel != world) {
            return players;
        }
        
        List<ServerPlayer> viewers = new ArrayList<>(players);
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
    private static Player iPortals$findViewer(ServerLevel world, UUID id, Operation<Player> original) {
        if (PacketRedirection.getForceRedirectDimension() != world.dimension()) {
            return original.call(world, id);
        }
        return world.getServer().getPlayerList().getPlayer(id);
    }
    
    @ModifyReturnValue(
        method = "inRange(Lnet/minecraft/world/entity/player/Player;Lorg/joml/Vector3dc;)Z",
        require = 0,
        at = @At("RETURN")
    )
    private static boolean iPortals$seesThroughPortal(boolean inRange, Player viewer, Vector3dc at) {
        ServerLevel world = iPortals$viewedLevel;
        if (world == null || inRange && viewer.level() == world) {
            return inRange;
        }
        
        return viewer instanceof ServerPlayer player && ImmPtlChunkTracking.isPlayerWatchingChunk(
            player, world.dimension(),
            SectionPos.blockToSectionCoord(at.x()), SectionPos.blockToSectionCoord(at.z())
        );
    }
}
