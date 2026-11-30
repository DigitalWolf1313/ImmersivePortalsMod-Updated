package qouteall.imm_ptl.core.mixin.client.particle;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.render.CrossPortalParticleRenderer;
import qouteall.imm_ptl.core.render.TransformationManager;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.teleportation.ParticleTeleportation;

@SuppressWarnings("resource")
@Mixin(ParticleEngine.class)
public class MixinParticleEngine implements IEParticleManager {
    @Shadow
    protected ClientLevel level;
    
    /**
     * Particles use the camera orientation to build camera-facing quads, while portal
     * rendering applies its rotation to the world model-view matrix. Give them the
     * corresponding transformed camera orientation for the duration of this render.
     */
    @WrapMethod(method = "extract")
    private void extractWithTransformedCamera(
        ParticlesRenderState renderState, Frustum frustum, Camera camera, float partialTick,
        Operation<Void> original
    ) {
        if (!WorldRenderInfo.isRendering() && !TransformationManager.isAnimationRunning()) {
            original.call(renderState, frustum, camera, partialTick);
            return;
        }
        
        Quaternionf oldRotation = new Quaternionf(camera.rotation());
        Vector3f oldLook = new Vector3f(camera.forwardVector());
        Vector3f oldUp = new Vector3f(camera.upVector());
        Vector3f oldLeft = new Vector3f(camera.leftVector());
        
        Matrix4f transformedView = TransformationManager.processTransformation(
            camera, new Matrix4f().rotation(new Quaternionf(oldRotation).conjugate())
        );
        
        try {
            // A particle's camera orientation is the inverse of the view rotation.
            camera.rotation().setFromUnnormalized(transformedView.invert()).normalize();
            
            // Sodium uses these vectors directly instead of camera.rotation().
            ((Vector3f) camera.forwardVector()).set(0, 0, -1).rotate(camera.rotation());
            ((Vector3f) camera.upVector()).set(0, 1, 0).rotate(camera.rotation());
            ((Vector3f) camera.leftVector()).set(-1, 0, 0).rotate(camera.rotation());
            original.call(renderState, frustum, camera, partialTick);
        }
        finally {
            camera.rotation().set(oldRotation);
            ((Vector3f) camera.forwardVector()).set(oldLook);
            ((Vector3f) camera.upVector()).set(oldUp);
            ((Vector3f) camera.leftVector()).set(oldLeft);
        }
    }
    
    // skip particle rendering for far portals
    @Inject(
        method = "extract",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onBeginRenderParticles(
        ParticlesRenderState renderState, Frustum frustum, Camera camera, float partialTick, CallbackInfo ci
    ) {
        if (PortalRendering.isRendering()) {
            if (RenderStates.getRenderedPortalNum() > 4) {
                ci.cancel();
                return;
            }
        }
        
        CrossPortalParticleRenderer.beginPass(camera);
    }
    
    // Particles that move through portals look up the portals of the world that is being ticked.
    @Inject(method = "tick", at = @At("HEAD"))
    private void onBeginTick(CallbackInfo ci) {
        if (level != null) {
            ParticleTeleportation.refresh(level);
        }
    }
    
    @Override
    public void ip_setWorld(ClientLevel world_) {
        level = world_;
    }
    
}
