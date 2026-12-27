package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(MoveControl.class)
public class MixinMoveControl_PortalAI {
    @Shadow
    @Final
    protected Mob mob;
    
    @WrapMethod(method = "setWantedPosition(DDDD)V")
    private void ip_moveToPortal(double x, double y, double z, double speed, Operation<Void> original) {
        Vec3 wanted = CrossPortalMobAI.redirectMove(mob, new Vec3(x, y, z));
        original.call(wanted.x, wanted.y, wanted.z, speed);
    }
}
