package qouteall.q_misc_util.platform;

import net.minecraft.client.KeyMapping;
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
    
    void postClientChunkLoad(LevelChunk chunk);
    
    void postClientChunkUnload(LevelChunk chunk);
}
