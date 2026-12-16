package qouteall.q_misc_util.platform;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Block;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Client side queries and actions that depend on the mod loader.
 * Each loader project provides {@code qouteall.q_misc_util.platform.PlatformClientImpl}.
 */
public interface PlatformClient {
    static PlatformClient get() {
        return PlatformClientHolder.INSTANCE;
    }
    
    /**
     * Must be called during mod construction so that the key is known before the options are loaded.
     */
    KeyMapping registerKeyMapping(KeyMapping keyMapping);
    
    /**
     * Must be called from {@code IPModEntryClient.initPortalRenderers()}.
     * The entry points call that method at the time their loader allows renderer registration.
     */
    <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> provider);
    
    void setBlockRenderLayer(Block block, RenderType renderType);
    
    void postClientChunkLoad(LevelChunk chunk);
    
    void postClientChunkUnload(LevelChunk chunk);
}
