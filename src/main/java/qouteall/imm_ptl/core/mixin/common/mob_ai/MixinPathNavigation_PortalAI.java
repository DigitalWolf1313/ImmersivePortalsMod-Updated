package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

import java.util.Set;

@Mixin(PathNavigation.class)
public class MixinPathNavigation_PortalAI {
    @Shadow
    @Final
    protected Mob mob;
    
    @ModifyVariable(
        method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;",
        at = @At("HEAD"),
        argsOnly = true
    )
    private Set<BlockPos> ip_pathToPortal(Set<BlockPos> targets) {
        return CrossPortalMobAI.redirectPathTargets(mob, targets);
    }
}
