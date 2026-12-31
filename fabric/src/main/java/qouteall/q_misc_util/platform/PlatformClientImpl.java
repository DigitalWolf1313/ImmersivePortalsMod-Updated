package qouteall.q_misc_util.platform;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public class PlatformClientImpl implements PlatformClient {
    @Override
    public KeyMapping registerKeyMapping(KeyMapping keyMapping) {
        return KeyMappingHelper.registerKeyMapping(keyMapping);
    }
    
    @Override
    public <T extends Entity> void registerEntityRenderer(
        EntityType<? extends T> type, EntityRendererProvider<T> provider
    ) {
        EntityRendererRegistry.register(type, provider);
    }
}
