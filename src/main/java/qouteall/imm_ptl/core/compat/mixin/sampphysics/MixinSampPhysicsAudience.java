package qouteall.imm_ptl.core.compat.mixin.sampphysics;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.samp.sampphysics.grid.Audience;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.network.PacketRedirection;

import java.util.UUID;

@Pseudo
@Mixin(value = Audience.class, remap = false)
public abstract class MixinSampPhysicsAudience {
    @Shadow
    @Final
    private ServerLevel level;
    
    @WrapMethod(method = "send")
    private void iPortals$redirectSend(Packet<?> packet, Operation<Void> original) {
        PacketRedirection.withForceRedirect(level, () -> original.call(packet));
    }
    
    @WrapOperation(
        method = "send",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getPlayerByUUID(Ljava/util/UUID;)Lnet/minecraft/world/entity/player/Player;"
        )
    )
    private Player iPortals$findViewer(ServerLevel world, UUID id, Operation<Player> original) {
        return world.getServer().getPlayerList().getPlayer(id);
    }
}
