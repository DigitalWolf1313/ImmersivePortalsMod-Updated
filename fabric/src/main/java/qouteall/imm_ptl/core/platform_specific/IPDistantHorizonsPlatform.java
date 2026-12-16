package qouteall.imm_ptl.core.platform_specific;

import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader;
import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Reaches the Distant Horizons classes whose names differ between mod loaders.
 * Only load this class when Distant Horizons is present.
 */
public class IPDistantHorizonsPlatform {
    public static IClientLevelWrapper getClientLevelWrapper(ClientLevel level) {
        return ClientLevelWrapper.getWrapper(level);
    }
    
    public static int getActiveFramebufferId() {
        return GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
    }
    
    public static int getVanillaFadeFramebufferId() {
        return GlDhVanillaFadeShader.INSTANCE.frameBuffer;
    }
}
