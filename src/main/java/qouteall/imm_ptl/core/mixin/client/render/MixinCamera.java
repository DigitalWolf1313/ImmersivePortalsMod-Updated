package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import qouteall.imm_ptl.core.render.TransformationManager;
import net.minecraft.client.DeltaTracker;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import org.spongepowered.asm.mixin.Unique;
import qouteall.imm_ptl.core.portal.Portal;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.ArrayDeque;
import java.util.Deque;

@Mixin(Camera.class)
public abstract class MixinCamera implements IECamera {
//    private static float lastClipSpaceResult = 1;
    
    @Shadow
    private Vec3 position;
    @Shadow
    private Level level;
    @Shadow
    private Entity entity;
    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow private float fovModifier;
    @Shadow private float oldFovModifier;
    
    @Override
    public void ip_copyFovModifiers(Camera camera) {
        IECamera other = (IECamera) camera;
        fovModifier = other.ip_getFovModifier();
        oldFovModifier = other.ip_getOldFovModifier();
    }
    
    @Override
    public float ip_getFovModifier() {
        return fovModifier;
    }
    
    @Override
    public float ip_getOldFovModifier() {
        return oldFovModifier;
    }
    
    @Override
    public void ip_copyRotation(Camera camera) {
        rotation.set(camera.rotation());
        forwards.set(camera.forwardVector());
        up.set(camera.upVector());
        left.set(camera.leftVector());
        xRot = camera.xRot();
        yRot = camera.yRot();
    }
    
    @Shadow
    protected abstract void setPosition(Vec3 vec3d_1);
    
    @Shadow
    public abstract Entity entity();
    
    @Inject(
        method = "update",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V",
            shift = At.Shift.AFTER
        )
    )
    private void onAlignedWithEntity(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!WorldRenderInfo.isRendering()) {
            ip_alignedPos = this.position;
        }
        if (WorldRenderInfo.isRendering()) {
            Camera this_ = (Camera) (Object) this;
            WorldRenderInfo.adjustCameraPos(this_);
            // Other camera mods can change the orientation, so the outer orientation is copied.
            ip_copyRotation(RenderStates.originalCamera);
        }
    }
    
    // The position that the entity alignment of the latest update produced for the outer view.
    // The cross portal view overwrites the camera position afterwards.
    @Unique
    private Vec3 ip_alignedPos;
    
    // The cross portal view moves the main camera into another dimension's coordinates without changing its level.
    // The per-tick probe sampling would then read the biome of the wrong place and flash the fog color.
    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/attribute/EnvironmentAttributeProbe;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;)V"
        )
    )
    private void ip_tickProbeAtAlignedPos(
        EnvironmentAttributeProbe probe, Level level, Vec3 pos, Operation<Void> original
    ) {
        Vec3 samplePos = ip_alignedPos != null ? ip_alignedPos : pos;
        original.call(probe, level, samplePos);
    }
    
    // Sample fluid at the portal destination instead of the camera's current position.
    private final Deque<CameraFluidSampleState> fluidSampleStack = new ArrayDeque<>();
    
    @Inject(
        method = "Lnet/minecraft/client/Camera;getFluidInCamera()Lnet/minecraft/world/level/material/FogType;",
        at = @At("HEAD")
    )
    private void onGetFluidInCameraHead(CallbackInfoReturnable<FogType> cir) {
        if (!PortalRendering.isRendering()) {
            return;
        }
        Portal portal = PortalRendering.getRenderingPortal();
        if (portal == null) {
            return;
        }
        
        fluidSampleStack.push(new CameraFluidSampleState(this.level, this.position));
        this.level = portal.getDestinationWorld();
        this.setPosition(portal.getDestPos());
    }
    
    @Inject(
        method = "Lnet/minecraft/client/Camera;getFluidInCamera()Lnet/minecraft/world/level/material/FogType;",
        at = @At("RETURN")
    )
    private void onGetFluidInCameraReturn(CallbackInfoReturnable<FogType> cir) {
        if (fluidSampleStack.isEmpty()) {
            return;
        }
        CameraFluidSampleState savedState = fluidSampleStack.pop();
        this.level = savedState.level();
        this.setPosition(savedState.position());
    }
    
    private record CameraFluidSampleState(Level level, Vec3 position) {}
    
//    @Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
//    private void onGetMaxZoomHead(float f, CallbackInfoReturnable<Float> cir) {
//        if (PortalRendering.isRendering()) {
//            cir.setReturnValue(lastClipSpaceResult);
//            cir.cancel();
//        }
//    }
//
//    // TODO using global variable to pass may be problematic when multiple camera objects are used
//    @Inject(method = "getMaxZoom", at = @At("RETURN"), cancellable = true)
//    private void onGetMaxZoomReturn(float f, CallbackInfoReturnable<Float> cir) {
//        lastClipSpaceResult = cir.getReturnValue();
//    }
    
    // to let the player be rendered when rendering portal
    @Inject(method = "Lnet/minecraft/client/Camera;isDetached()Z", at = @At("HEAD"), cancellable = true)
    private void onIsThirdPerson(CallbackInfoReturnable<Boolean> cir) {
        if (CrossPortalEntityRenderer.shouldRenderPlayerDefault()) {
            cir.setReturnValue(true);
        }
    }
    
    @Override
    public void ip_resetState(Vec3 pos, ClientLevel currWorld) {
        setPosition(pos);
        level = currWorld;
    }
    
    @Override
    public float ip_getCameraY() {
        return eyeHeight;
    }
    
    @Override
    public float ip_getLastCameraY() {
        return eyeHeightOld;
    }
    
    @Override
    public void ip_setCameraY(float cameraY_, float lastCameraY_) {
        eyeHeight = cameraY_;
        eyeHeightOld = lastCameraY_;
    }
    
    @Override
    public void portal_setPos(Vec3 pos) {
        setPosition(pos);
    }
    
    @Override
    public void portal_setFocusedEntity(Entity arg) {
        entity = arg;
    }
    
    // The cached view rotation feeds the culling frustum, the chunk draws and the level render state.
    // Transforming it where it is built keeps all of them consistent.
    @WrapOperation(
        method = "getViewRotationMatrix",
        at = @At(
            value = "INVOKE",
            target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;",
            remap = false
        )
    )
    private Matrix4f ip_transformViewRotation(Matrix4f instance, Quaternionfc quat, Operation<Matrix4f> original) {
        original.call(instance, quat);
        instance.set(TransformationManager.processTransformation((Camera) (Object) this, instance));
        return instance;
    }
}
