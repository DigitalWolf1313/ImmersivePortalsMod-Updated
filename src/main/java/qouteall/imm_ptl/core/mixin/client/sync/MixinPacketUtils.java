package qouteall.imm_ptl.core.mixin.client.sync;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.portal_memory.ClientPortalMemory;

@Mixin(PacketUtils.class)
public class MixinPacketUtils {
    @WrapOperation(
        method = "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/thread/BlockableEventLoop;executeIfPossible(Ljava/lang/Runnable;)V"
        )
    )
    private static void ip_handleInServerWorld(
        BlockableEventLoop<?> executor, Runnable handle, Operation<Void> original,
        @Local(argsOnly = true) Packet<?> packet,
        @Local(argsOnly = true) PacketListener listener
    ) {
        if (!(listener instanceof ClientPacketListener)) {
            original.call(executor, handle);
            return;
        }
        original.call(executor, (Runnable) () -> {
            if (!ClientPortalMemory.handleInServerWorld(packet, handle)) {
                handle.run();
            }
        });
    }
}
