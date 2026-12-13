package qouteall.q_misc_util.backport.network;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * Provides the payload API of newer Minecraft versions on top of 1.20.1 channel packets.
 */
public interface CustomPacketPayload {
    @NotNull Type<? extends CustomPacketPayload> type();
    
    record Type<T extends CustomPacketPayload>(ResourceLocation id) {
    }
}
