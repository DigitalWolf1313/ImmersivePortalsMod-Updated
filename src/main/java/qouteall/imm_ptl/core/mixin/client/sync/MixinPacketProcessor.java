package qouteall.imm_ptl.core.mixin.client.sync;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.portal_memory.ClientPortalMemory;

@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public class MixinPacketProcessor {
    @WrapOperation(
        method = "handle",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"
        )
    )
    private void ip_handleInServerWorld(Packet<?> packet, PacketListener listener, Operation<Void> original) {
        if (!(listener instanceof ClientPacketListener) ||
            !ClientPortalMemory.handleInServerWorld(packet, () -> original.call(packet, listener))
        ) {
            original.call(packet, listener);
        }
    }
}
