package qouteall.imm_ptl.core.mixin.common.mob_ai;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

// ServerPlayer does things at its own position before calling the super method.
@Mixin({LivingEntity.class, ServerPlayer.class})
public class MixinHurtServer_PortalAI {
    @WrapMethod(method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z")
    private boolean ip_hurtAtRealPosition(
        ServerLevel level, DamageSource source, float damage, Operation<Boolean> original
    ) {
        return CrossPortalMobAI.hurtAtRealPosition(
            (LivingEntity) (Object) this, level, source, damage, original
        );
    }
}
