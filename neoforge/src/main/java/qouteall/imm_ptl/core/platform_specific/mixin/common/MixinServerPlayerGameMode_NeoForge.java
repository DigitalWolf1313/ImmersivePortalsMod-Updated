package qouteall.imm_ptl.core.platform_specific.mixin.common;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationServer;

/**
 * NeoForge moves the block removal of {@code destroyBlock} into a new private method.
 * The common mixin does not redirect that method,
 * so it would remove the block in the player's own dimension.
 */
@Mixin(ServerPlayerGameMode.class)
public class MixinServerPlayerGameMode_NeoForge {
    @Shadow
    protected ServerLevel level;
    
    @Redirect(
        method = "removeBlock",
        at = @At(
            value = "FIELD",
            opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;level:Lnet/minecraft/server/level/ServerLevel;"
        )
    )
    private ServerLevel ip_redirectLevelInRemoveBlock(ServerPlayerGameMode instance) {
        BlockManipulationServer.Context redirect = BlockManipulationServer.REDIRECT_CONTEXT.get();
        if (redirect != null) {
            return redirect.world();
        }
        return level;
    }
}
