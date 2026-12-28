package qouteall.imm_ptl.core.platform_specific;

import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;

public interface IEFabricRenderContextHolder {
    void ip_setFabricRenderContext(LevelRenderContextImpl context);
}
