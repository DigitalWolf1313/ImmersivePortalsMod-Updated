package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_SharedViewArea {
    // Portal views never reposition the view area.
    // Repositioning for the portal camera would replace the active sections and invalidate the occlusion graph
    // that the outer view of the same dimension still uses.
    // The portal view fetches its sections by itself in VisibleSectionDiscovery.
    @WrapOperation(
        method = "repositionCamera",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ViewArea;repositionCamera(Lnet/minecraft/core/SectionPos;)Z"
        ),
        require = 0
    )
    private boolean ip_skipRepositionInPortalView(
        ViewArea viewArea, SectionPos cameraSectionPos, Operation<Boolean> original
    ) {
        if (WorldRenderInfo.isRendering()) {
            return false;
        }
        return original.call(viewArea, cameraSectionPos);
    }
}
