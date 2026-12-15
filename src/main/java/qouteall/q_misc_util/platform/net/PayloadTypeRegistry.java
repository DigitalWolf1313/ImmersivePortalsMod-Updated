package qouteall.q_misc_util.platform.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects the payload types.
 * The loader's glue code registers them after all the mod's initialization has run,
 * because NeoForge needs the handlers at the time of registration.
 */
public final class PayloadTypeRegistry<B extends FriendlyByteBuf> {
    public record Entry<B extends FriendlyByteBuf, T extends CustomPacketPayload>(
        CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec
    ) {}
    
    private static final PayloadTypeRegistry<RegistryFriendlyByteBuf> CLIENTBOUND_PLAY = new PayloadTypeRegistry<>();
    private static final PayloadTypeRegistry<RegistryFriendlyByteBuf> SERVERBOUND_PLAY = new PayloadTypeRegistry<>();
    private static final PayloadTypeRegistry<FriendlyByteBuf> CLIENTBOUND_CONFIGURATION = new PayloadTypeRegistry<>();
    private static final PayloadTypeRegistry<FriendlyByteBuf> SERVERBOUND_CONFIGURATION = new PayloadTypeRegistry<>();
    
    public static PayloadTypeRegistry<RegistryFriendlyByteBuf> clientboundPlay() {
        return CLIENTBOUND_PLAY;
    }
    
    public static PayloadTypeRegistry<RegistryFriendlyByteBuf> serverboundPlay() {
        return SERVERBOUND_PLAY;
    }
    
    public static PayloadTypeRegistry<FriendlyByteBuf> clientboundConfiguration() {
        return CLIENTBOUND_CONFIGURATION;
    }
    
    public static PayloadTypeRegistry<FriendlyByteBuf> serverboundConfiguration() {
        return SERVERBOUND_CONFIGURATION;
    }
    
    private final List<Entry<B, ?>> entries = new ArrayList<>();
    
    private PayloadTypeRegistry() {
    }
    
    public <T extends CustomPacketPayload> void register(
        CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec
    ) {
        entries.add(new Entry<>(type, codec));
    }
    
    public List<Entry<B, ?>> entries() {
        return entries;
    }
}
