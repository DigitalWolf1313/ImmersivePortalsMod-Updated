package qouteall.q_misc_util.backport.network;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

public class ByteBufCodecs {
    /**
     * Only supports built-in registries, because the buffer has no registry access.
     */
    public static <T> StreamCodec<RegistryFriendlyByteBuf, T> registry(
        ResourceKey<? extends Registry<T>> registryKey
    ) {
        return StreamCodec.of(
            (buf, value) -> buf.writeId(getRegistry(registryKey), value),
            buf -> buf.readById(getRegistry(registryKey))
        );
    }
    
    @SuppressWarnings("unchecked")
    private static <T> Registry<T> getRegistry(ResourceKey<? extends Registry<T>> registryKey) {
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(registryKey.location());
        if (registry == null) {
            throw new IllegalArgumentException("Not a built-in registry " + registryKey.location());
        }
        return (Registry<T>) registry;
    }
}
