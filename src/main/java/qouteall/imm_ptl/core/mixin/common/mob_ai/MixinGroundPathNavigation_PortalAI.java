package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

import java.util.Set;

@Mixin(GroundPathNavigation.class)
public abstract class MixinGroundPathNavigation_PortalAI extends PathNavigation {
    private MixinGroundPathNavigation_PortalAI() {
        super(null, null);
    }
    
    // Vanilla moves an airborne or buried target to the surface and rejects one in an unloaded chunk.
    // A projected target has to be redirected before that, while it is still at its apparent position.
    @ModifyVariable(
        method = "createPath(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/pathfinder/Path;",
        at = @At("HEAD"),
        argsOnly = true
    )
    private BlockPos ip_pathToPortal(BlockPos pos) {
        return CrossPortalMobAI.redirectPathTargets(mob, Set.of(pos)).iterator().next();
    }
    
    @ModifyReturnValue(method = "canUpdatePath()Z", at = @At("RETURN"))
    private boolean ip_pathInAirAfterArrival(boolean original) {
        return original || CrossPortalMobAI.canPathInAir(mob);
    }
}
