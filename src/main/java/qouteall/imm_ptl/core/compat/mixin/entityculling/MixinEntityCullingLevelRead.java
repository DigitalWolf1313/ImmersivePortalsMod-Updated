package qouteall.imm_ptl.core.compat.mixin.entityculling;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// The culling thread runs while the render thread temporarily points Minecraft.level at portal destinations.
// The player's level stays the same during that time.
@Pseudo
@Mixin(
    targets = {
        "dev.tr7zw.entityculling.provider.DirectProvider",
        "dev.tr7zw.entityculling.EntityCullingModBase"
    },
    remap = false
)
public class MixinEntityCullingLevelRead {
    @WrapOperation(
        method = {"prepareChunk", "extractEntityData"},
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;level:Lnet/minecraft/client/multiplayer/ClientLevel;",
            opcode = Opcodes.GETFIELD,
            remap = true
        ),
        require = 0
    )
    private ClientLevel ip_usePlayerLevel(Minecraft client, Operation<ClientLevel> original) {
        var player = client.player;
        if (player != null && player.level() instanceof ClientLevel level) {
            return level;
        }
        return original.call(client);
    }
}
