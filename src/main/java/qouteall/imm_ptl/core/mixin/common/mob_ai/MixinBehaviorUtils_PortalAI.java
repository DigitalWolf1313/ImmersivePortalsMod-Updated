package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;

import java.util.Optional;
import java.util.UUID;

@Mixin(BehaviorUtils.class)
public class MixinBehaviorUtils_PortalAI {
    // A projected entity is not in the entity lookup of the level that it appears in.
    @Inject(
        method = "getLivingEntityFromUUIDMemory(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;)Ljava/util/Optional;",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void ip_findProjected(
        LivingEntity body, MemoryModuleType<UUID> memoryType,
        CallbackInfoReturnable<Optional<LivingEntity>> cir
    ) {
        UUID uuid = body.getBrain().getMemory(memoryType).orElse(null);
        if (uuid != null) {
            LivingEntity projected = CrossPortalMobAI.projectedByUuid(body, uuid);
            if (projected != null) {
                cir.setReturnValue(Optional.of(projected));
            }
        }
    }
}
