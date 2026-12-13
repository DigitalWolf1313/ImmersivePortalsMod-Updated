package qouteall.q_misc_util.backport.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PayloadTypeRegistry<B extends FriendlyByteBuf> {
    private static final PayloadTypeRegistry<RegistryFriendlyByteBuf> PLAY_S2C = new PayloadTypeRegistry<>();
    private static final PayloadTypeRegistry<RegistryFriendlyByteBuf> PLAY_C2S = new PayloadTypeRegistry<>();
    
    private final Map<ResourceLocation, StreamCodec<?, ?>> codecs = new ConcurrentHashMap<>();
    
    private PayloadTypeRegistry() {
    }
    
    public static PayloadTypeRegistry<RegistryFriendlyByteBuf> playS2C() {
        return PLAY_S2C;
    }
    
    public static PayloadTypeRegistry<RegistryFriendlyByteBuf> playC2S() {
        return PLAY_C2S;
    }
    
    public <T extends CustomPacketPayload> StreamCodec<? super B, T> register(
        CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec
    ) {
        codecs.put(type.id(), codec);
        return codec;
    }
    
    @SuppressWarnings("unchecked")
    private <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, T> getCodec(ResourceLocation id) {
        StreamCodec<?, ?> codec = codecs.get(id);
        if (codec == null) {
            throw new IllegalStateException("Payload type is not registered: " + id);
        }
        return (StreamCodec<RegistryFriendlyByteBuf, T>) codec;
    }
    
    static <T extends CustomPacketPayload> FriendlyByteBuf encode(
        PayloadTypeRegistry<RegistryFriendlyByteBuf> registry, T payload
    ) {
        StreamCodec<RegistryFriendlyByteBuf, T> codec = registry.getCodec(payload.type().id());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer());
        codec.encode(buf, payload);
        return buf;
    }
    
    static <T extends CustomPacketPayload> T decode(
        PayloadTypeRegistry<RegistryFriendlyByteBuf> registry, ResourceLocation id, FriendlyByteBuf source
    ) {
        StreamCodec<RegistryFriendlyByteBuf, T> codec = registry.getCodec(id);
        return codec.decode(new RegistryFriendlyByteBuf(source));
    }
}
