package qouteall.q_misc_util.platform;

import net.minecraft.client.KeyMapping;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayList;
import java.util.List;

public class PlatformClientImpl implements PlatformClient {
    /**
     * The entry point registers these when NeoForge asks for the key mappings.
     */
    public static final List<KeyMapping> KEY_MAPPINGS = new ArrayList<>();
    
    @Override
    public KeyMapping registerKeyMapping(KeyMapping keyMapping) {
        KEY_MAPPINGS.add(keyMapping);
        return keyMapping;
    }
    
    @Override
    public void postClientChunkLoad(LevelChunk chunk) {
        NeoForge.EVENT_BUS.post(new ChunkEvent.Load(chunk, false));
    }
    
    @Override
    public void postClientChunkUnload(LevelChunk chunk) {
        NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(chunk));
    }
}
