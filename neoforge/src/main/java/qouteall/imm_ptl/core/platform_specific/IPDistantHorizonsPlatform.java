package qouteall.imm_ptl.core.platform_specific;

import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer_neoforge;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader_neoforge;
import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper_neoforge;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Reaches the Distant Horizons classes whose names differ between mod loaders.
 * The merged Distant Horizons jar gives its NeoForge classes a {@code _neoforge} suffix.
 * Only load this class when Distant Horizons is present.
 */
public class IPDistantHorizonsPlatform {
    public static IClientLevelWrapper getClientLevelWrapper(ClientLevel level) {
        return ClientLevelWrapper_neoforge.getWrapper(level);
    }
    
    public static int getActiveFramebufferId() {
        return GlDhMetaRenderer_neoforge.INSTANCE.getActiveFramebufferId();
    }
    
    public static int getVanillaFadeFramebufferId() {
        return GlDhVanillaFadeShader_neoforge.INSTANCE.frameBuffer;
    }
}
