package qouteall.imm_ptl.core.ducks;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import qouteall.imm_ptl.core.render.context_management.DimensionRenderHelper;

public interface IEGameRenderer {
    void ip_setLightmap(Lightmap lightmap, LightmapRenderStateExtractor extractor);
    
    default void ip_setLightmapOf(DimensionRenderHelper helper) {
        ip_setLightmap(helper.lightmapTexture, helper.lightmapExtractor);
    }
    
    Lightmap ip_getLightmap();
    
    LightmapRenderStateExtractor ip_getLightmapExtractor();
    
    GameRenderState ip_getGameRenderState();
    
    void ip_setGameRenderState(GameRenderState state);
    
    void ip_setFeatureRenderDispatcher(net.minecraft.client.renderer.feature.FeatureRenderDispatcher dispatcher);
    
    net.minecraft.client.renderer.feature.FeatureRenderDispatcher ip_getFeatureRenderDispatcher();
    
    /**
     * Updates the camera, extracts the render states and renders the level.
     * The level, level renderer, camera and game render state must already be swapped.
     */
    void ip_renderPortalView(DeltaTracker deltaTracker);
    
    /**
     * Rewrites the global settings uniform that holds the camera position.
     * It must be called after the level and game render state are switched back to the outer view.
     */
    void ip_restoreGlobalSettings(DeltaTracker deltaTracker, GameRenderState outerState);
    
    void ip_setFrameBuffer(RenderTarget buffer);
    
    void ip_setRenderBuffers(RenderBuffers renderBuffers);
    
    boolean ip_getDoRenderHand();
    
    void ip_setDoRenderHand(boolean cond);
    
    FogRenderer ip_getFogRenderer();
    
    void ip_setCamera(Camera camera);
    
    void ip_setIsRenderingPanorama(boolean cond);
}
