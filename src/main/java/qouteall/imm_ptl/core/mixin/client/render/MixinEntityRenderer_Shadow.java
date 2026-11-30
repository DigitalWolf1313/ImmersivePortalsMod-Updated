package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_Shadow<T extends Entity, S extends EntityRenderState> {
    @Shadow
    protected abstract float getShadowRadius(S state);
    
    @Shadow
    protected abstract float getShadowStrength(S state);
    
    // Vanilla would sample the entity's own world at the entity's source coordinates.
    @WrapOperation(
        method = "finalizeRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;extractShadow(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/level/Level;)V"
        )
    )
    private void ip_extractProjectionShadow(
        EntityRenderer<T, S> instance, S state, Minecraft minecraft, Level level, Operation<Void> original
    ) {
        if (CrossPortalEntityRenderer.isRenderingEntityProjection) {
            float size = Math.min(this.getShadowRadius(state), 32.0F);
            CrossPortalEntityRenderer.extractProjectionShadow(state, size, this.getShadowStrength(state));
            return;
        }
        original.call(instance, state, minecraft, level);
    }
}
