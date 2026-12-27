package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

@Mixin(GroundPathNavigation.class)
public abstract class MixinGroundPathNavigation_PortalAI extends PathNavigation {
    private MixinGroundPathNavigation_PortalAI() {
        super(null, null);
    }
    
    @ModifyReturnValue(method = "canUpdatePath()Z", at = @At("RETURN"))
    private boolean ip_pathInAirAfterArrival(boolean original) {
        return original || CrossPortalMobAI.canPathInAir(mob);
    }
}
