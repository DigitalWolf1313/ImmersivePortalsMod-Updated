package qouteall.imm_ptl.core.compat.mixin.sampphysics;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.UUID;

@Pseudo
@Mixin(targets = "dev.samp.sampphysics.grid.Audience", remap = false)
public abstract class MixinSampPhysicsAudience {
    @Unique
    private ServerLevel iPortals$level;
    
    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;)V", require = 0, at = @At("RETURN"))
    private void iPortals$onCreated(ServerLevel level, CallbackInfo ci) {
        iPortals$level = level;
    }
    
    @WrapMethod(method = "send(Lnet/minecraft/network/protocol/Packet;)V", require = 0)
    private void iPortals$redirectSend(Packet<?> packet, Operation<Void> original) {
        if (iPortals$level == null) {
            original.call(packet);
            return;
        }
        PacketRedirection.withForceRedirect(iPortals$level, () -> original.call(packet));
    }
    
    @WrapOperation(
        method = "send",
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
}
