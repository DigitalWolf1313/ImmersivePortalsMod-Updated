package qouteall.imm_ptl.core.mixin.common.interaction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import qouteall.imm_ptl.core.block_manipulation.SpearThroughPortal;

@Mixin(Player.class)
public class MixinPlayer_Spear {
    @WrapMethod(method = "stabAttack")
    private boolean ip$stabThroughPortals(
        EquipmentSlot slot, Entity target, float baseDamage,
        boolean dealsDamage, boolean dealsKnockback, boolean dismounts,
        Operation<Boolean> original
    ) {
        if ((Object) this instanceof ServerPlayer player) {
            return SpearThroughPortal.stab(player, target, () -> original.call(
                slot, target, baseDamage, dealsDamage, dealsKnockback, dismounts
            ));
        }
        return original.call(slot, target, baseDamage, dealsDamage, dealsKnockback, dismounts);
    }
}
