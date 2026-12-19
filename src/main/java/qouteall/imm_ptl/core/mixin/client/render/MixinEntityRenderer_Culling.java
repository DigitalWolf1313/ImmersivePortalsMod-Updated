package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_Culling {
    // Vanilla culls with the hitbox of the current tick, but the entity is drawn at the interpolated position.
    // After a portal teleport these can be far apart, which makes the entity vanish while its drawn position is on screen.
    @WrapOperation(
        method = "shouldRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z",
            ordinal = 0
        )
    )
    private boolean ip_cullAtRenderPosition(
        Frustum culler, AABB box, Operation<Boolean> original,
        @Local(argsOnly = true) Entity entity
    ) {
        if (original.call(culler, box)) {
            return true;
        }
        AABB renderBox = CrossPortalEntityRenderer.getCullingBoxAtRenderPos(entity, box);
        return renderBox != null && original.call(culler, renderBox);
    }
}
