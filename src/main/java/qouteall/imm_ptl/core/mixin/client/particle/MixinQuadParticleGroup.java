package qouteall.imm_ptl.core.mixin.client.particle;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.CrossPortalParticleRenderer;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(QuadParticleGroup.class)
public class MixinQuadParticleGroup {
    @Shadow
    @Final
    @Mutable
    QuadParticleRenderState particleTypeRenderState;
    
    @Unique
    private final ArrayDeque<QuadParticleRenderState> ip_savedRenderStates = new ArrayDeque<>();
    
    // The group's render state is drawn and cleared by whichever view renders it.
    // A portal view fills its own state so that it does not mix with the particles of the outer view.
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void ip_useOwnRenderStateInPortalView(
        Frustum frustum, Camera camera, float partialTick,
        CallbackInfoReturnable<ParticleGroupRenderState> cir
    ) {
        if (WorldRenderInfo.isRendering()) {
            ip_savedRenderStates.push(particleTypeRenderState);
            particleTypeRenderState = new QuadParticleRenderState();
        }
    }
    
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void ip_restoreRenderState(
        Frustum frustum, Camera camera, float partialTick,
        CallbackInfoReturnable<ParticleGroupRenderState> cir
    ) {
        if (WorldRenderInfo.isRendering() && !ip_savedRenderStates.isEmpty()) {
            particleTypeRenderState = ip_savedRenderStates.pop();
        }
    }
    
    // The frustum belongs to the rendered world, so a particle of another world is tested at its ghost position.
    // Without this, the ghost of a particle is culled whenever its real position is outside the frustum.
    @WrapOperation(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/culling/Frustum;pointInFrustum(DDD)Z"
        )
    )
    private boolean wrapFrustumCheck(
        Frustum frustum, double x, double y, double z, Operation<Boolean> original,
        @Local SingleQuadParticle particle, @Local(argsOnly = true) float partialTick
    ) {
        if (original.call(frustum, x, y, z)) {
            return true;
        }
        
        Portal ghostPortal = CrossPortalParticleRenderer.findGhostPortal(particle, partialTick);
        if (ghostPortal == null) {
            return false;
        }
        
        Vec3 ghostPos = ghostPortal.transformPoint(new Vec3(x, y, z));
        return original.call(frustum, ghostPos.x, ghostPos.y, ghostPos.z);
    }
    
    // Particles of other worlds are skipped and particles touching a portal are drawn a second time through it.
    @WrapOperation(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/particle/SingleQuadParticle;extract(Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;Lnet/minecraft/client/Camera;F)V"
        )
    )
    private void wrapParticleExtract(
        SingleQuadParticle particle, QuadParticleRenderState renderState, Camera camera, float partialTick,
        Operation<Void> original
    ) {
        if (RenderStates.shouldRenderParticle(particle, partialTick)) {
            original.call(particle, renderState, camera, partialTick);
        }
        
        Portal ghostPortal = CrossPortalParticleRenderer.findGhostPortal(particle, partialTick);
        if (ghostPortal != null) {
            CrossPortalParticleRenderer.renderGhost(
                particle, ghostPortal, renderState, camera, partialTick, original
            );
        }
    }
}
