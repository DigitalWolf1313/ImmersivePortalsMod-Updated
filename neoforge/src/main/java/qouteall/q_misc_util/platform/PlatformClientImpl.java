package qouteall.q_misc_util.platform;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Block;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayList;
import java.util.List;

public class PlatformClientImpl implements PlatformClient {
    /**
     * The entry point registers these when NeoForge asks for the key mappings.
     */
    public static final List<KeyMapping> KEY_MAPPINGS = new ArrayList<>();
    
    /**
     * Entity renderers can only be registered while NeoForge fires its registration event.
     * The entry point sets this field for the duration of that event.
     */
    public static EntityRenderersEvent.RegisterRenderers rendererEvent;
    
    @Override
    public KeyMapping registerKeyMapping(KeyMapping keyMapping) {
        KEY_MAPPINGS.add(keyMapping);
        return keyMapping;
    }
    
    @Override
    public <T extends Entity> void registerEntityRenderer(
        EntityType<? extends T> type, EntityRendererProvider<T> provider
    ) {
        if (rendererEvent == null) {
            throw new IllegalStateException("Entity renderers can only be registered during the renderer registration event");
        }
        rendererEvent.registerEntityRenderer(type, provider);
    }
    
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockRenderLayer(Block block, RenderType renderType) {
        ItemBlockRenderTypes.setRenderLayer(block, renderType);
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
