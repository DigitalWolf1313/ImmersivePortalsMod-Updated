package qouteall.imm_ptl.core.render.context_management;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.world.level.Level;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.q_misc_util.Helper;

public class DimensionRenderHelper {
    private static final Minecraft client = Minecraft.getInstance();
    public final Level world;
    
    public final Lightmap lightmapTexture;
    public final LightmapRenderStateExtractor lightmapExtractor;
    
    public DimensionRenderHelper(Level world) {
        this.world = world;
        
        if (client.level == world) {
            IEGameRenderer gameRenderer = (IEGameRenderer) client.gameRenderer;
            lightmapTexture = gameRenderer.ip_getLightmap();
            lightmapExtractor = gameRenderer.ip_getLightmapExtractor();
        }
        else {
            lightmapTexture = new Lightmap();
            lightmapExtractor = new LightmapRenderStateExtractor(client.gameRenderer, client);
            Helper.log("Created lightmap for " + world.dimension().identifier());
        }
    }
    
    private boolean isMainLightmap() {
        return lightmapTexture == ((IEGameRenderer) client.gameRenderer).ip_getLightmap();
    }
    
    public void tick() {
        if (!isMainLightmap()) {
            lightmapExtractor.tick();
        }
    }
    
    public void cleanUp() {
        if (!isMainLightmap()) {
            lightmapTexture.close();
        }
    }
    
}
