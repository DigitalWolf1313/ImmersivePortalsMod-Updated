package qouteall.imm_ptl.core.platform_specific.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LightTexture;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Unique;
import qouteall.imm_ptl.core.render.CrossPortalParticleRenderer;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.TransformationManager;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import java.util.function.Predicate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public class MixinParticleEngine_NeoForge {
    // LevelRenderer only calls this overload, and the vanilla overload delegates to it.
    @Unique
    private static final String RENDER_WITH_FRUSTUM = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V";
    
    /**
     * Particles use the camera orientation to build camera-facing quads, while portal
     * rendering applies its rotation to the world model-view matrix. Give them the
     * corresponding transformed camera orientation for the duration of this render.
     */
    @WrapMethod(method = RENDER_WITH_FRUSTUM)
    private void ip_renderWithTransformedCamera(
        LightTexture lightTexture, Camera camera, float partialTick,
        Frustum frustum, Predicate<ParticleRenderType> renderTypePredicate, Operation<Void> original
    ) {
        if (!WorldRenderInfo.isRendering() && !TransformationManager.isAnimationRunning()) {
            original.call(lightTexture, camera, partialTick, frustum, renderTypePredicate);
            return;
        }

        Quaternionf oldRotation = new Quaternionf(camera.rotation());
        Vector3f oldLook = new Vector3f(camera.getLookVector());
        Vector3f oldUp = new Vector3f(camera.getUpVector());
        Vector3f oldLeft = new Vector3f(camera.getLeftVector());

        Matrix4f transformedView = TransformationManager.processTransformation(
            camera, new Matrix4f().rotation(new Quaternionf(oldRotation).conjugate())
        );

        try {
            // A particle's camera orientation is the inverse of the view rotation.
            camera.rotation().setFromUnnormalized(transformedView.invert()).normalize();
            // Sodium uses these vectors directly instead of camera.rotation().
            camera.getLookVector().set(0, 0, -1).rotate(camera.rotation());
            camera.getUpVector().set(0, 1, 0).rotate(camera.rotation());
            camera.getLeftVector().set(-1, 0, 0).rotate(camera.rotation());
            original.call(lightTexture, camera, partialTick, frustum, renderTypePredicate);
        }
        finally {
            camera.rotation().set(oldRotation);
            camera.getLookVector().set(oldLook);
            camera.getUpVector().set(oldUp);
            camera.getLeftVector().set(oldLeft);
        }
    }
    
    @WrapMethod(method = RENDER_WITH_FRUSTUM)
    private void ip_clipParticles(
        LightTexture lightTexture, Camera camera, float partialTick,
        Frustum frustum, Predicate<ParticleRenderType> renderTypePredicate, Operation<Void> original
    ) {
        FrontClipping.beginParticleClipping();
        try {
            original.call(lightTexture, camera, partialTick, frustum, renderTypePredicate);
        }
        finally {
            FrontClipping.endParticleClipping();
        }
    }
    
    // skip particle rendering for far portals
    @Inject(method = RENDER_WITH_FRUSTUM, at = @At("HEAD"), cancellable = true)
    private void ip_onBeginRender(
        LightTexture lightTexture, Camera camera, float partialTick,
        Frustum frustum, Predicate<ParticleRenderType> renderTypePredicate, CallbackInfo ci
    ) {
        if (PortalRendering.isRendering() && PortalRendering.getPortalLayer() > 4) {
            ci.cancel();
            return;
        }

        CrossPortalParticleRenderer.beginPass(camera);
    }
    
    // maybe incompatible with sodium and iris
    @WrapOperation(
        method = RENDER_WITH_FRUSTUM,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"
        )
    )
    private void ip_renderParticle(
        Particle particle, VertexConsumer vertexConsumer, Camera camera, float partialTick,
        Operation<Void> original
    ) {
        if (RenderStates.shouldRenderParticle(particle, partialTick)) {
            original.call(particle, vertexConsumer, camera, partialTick);
        }

        Portal ghostPortal = CrossPortalParticleRenderer.findGhostPortal(particle, partialTick);
        if (ghostPortal != null) {
            CrossPortalParticleRenderer.renderGhost(
                particle, ghostPortal, vertexConsumer, camera, partialTick, original
            );
        }
    }
    
    // NeoForge culls particles by their own position, which must not hide the copy behind a portal.
    @WrapOperation(
        method = RENDER_WITH_FRUSTUM,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean ip_keepGhostParticles(
        Frustum frustum, AABB box, Operation<Boolean> original,
        @Local Particle particle, @Local(argsOnly = true) float partialTick
    ) {
        return original.call(frustum, box) ||
            CrossPortalParticleRenderer.findGhostPortal(particle, partialTick) != null;
    }
}
