package qouteall.imm_ptl.core.compat.mixin.distanthorizons;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/**
 * Since Minecraft 26.2, Distant Horizons picks the level of a render pass from the player's level.
 * During a portal view on the render thread, the rendered level is used instead.
 * Otherwise the portal view draws the LODs, clouds and lightmap of the player's dimension.
 */
@Pseudo
@Mixin(
    targets = "com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper",
    remap = false
)
public abstract class MixinDistantHorizonsRenderLevel {
    @ModifyVariable(
        method = "getWrapperIfDifferent",
        at = @At("HEAD"),
        argsOnly = true,
        remap = false,
        require = 0
    )
    private static ClientLevel ip$useRenderedLevelInPortalView(ClientLevel level) {
        if (!WorldRenderInfo.isRendering() || !Minecraft.getInstance().isSameThread()) {
            return level;
        }
        
        ClientLevel renderedLevel = Minecraft.getInstance().level;
        return renderedLevel != null ? renderedLevel : level;
    }
}
