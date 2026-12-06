package qouteall.imm_ptl.core.mixin.client;

import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEInterpolationHandler;

@Mixin(AbstractInterpolationHandler.class)
public abstract class MixinInterpolationHandler_C implements IEInterpolationHandler {
    @Shadow
    @Final
    protected Entity entity;
    
    @Shadow
    protected int interpolationSteps;
    
    @Shadow
    protected abstract void interpolateTo(PositionPath position, float yRot, float xRot);
    
    // The vanilla step counter is not exposed, so the remaining steps are tracked here.
    @Unique
    private int ip_remainingSteps;
    
    @Override
    public int ip_getRemainingSteps() {
        InterpolationHandler self = (InterpolationHandler) (Object) this;
        return self.hasActiveInterpolation() ? ip_remainingSteps : 0;
    }
    
    @Override
    public void ip_interpolateTo(Vec3 pos, float yRot, float xRot, int steps) {
        InterpolationHandler self = (InterpolationHandler) (Object) this;
        
        // Vanilla keeps the running interpolation when the target is unchanged.
        // Cancelling first makes the new interpolation always take the entity's current position as its baseline.
        if (steps > 0) {
            self.cancel();
        }
        
        int oldSteps = interpolationSteps;
        interpolationSteps = steps;
        try {
            interpolateTo(PositionPath.of(pos), yRot, xRot);
        }
        finally {
            interpolationSteps = oldSteps;
        }
    }
    
    @Inject(
        method = "interpolateTo(Lnet/minecraft/world/entity/PositionPath;FF)V",
        at = @At("RETURN")
    )
    private void onInterpolateTo(PositionPath position, float yRot, float xRot, CallbackInfo ci) {
        ip_remainingSteps = interpolationSteps;
        
        // Applies the target position immediately when client entity interpolation is disabled.
        if (!IPGlobal.allowClientEntityPosInterpolation
            && (entity instanceof LivingEntity || entity instanceof AbstractMinecart)
        ) {
            entity.setPos(position.endPosition());
        }
    }
    
    @Inject(method = "interpolate", at = @At("TAIL"))
    private void onInterpolate(CallbackInfo ci) {
        if (ip_remainingSteps > 0) {
            ip_remainingSteps--;
        }
    }
}
