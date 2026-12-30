package qouteall.imm_ptl.core.compat.mixin.createfly;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.zurrtum.create.client.flywheel.impl.visualization.VisualizationManagerImpl", remap = false)
public class MixinCreateFlyVisualizationManager {
    @ModifyExpressionValue(
        method = "supportsVisualization",
        require = 0,
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;level:Lnet/minecraft/client/multiplayer/ClientLevel;"
        )
    )
    private static ClientLevel iPortals$allowOtherDimensions(
        ClientLevel current, @Local(argsOnly = true) LevelAccessor level
    ) {
        if (current != null && level.getClass() == ClientLevel.class) {
            return (ClientLevel) level;
        }
        return current;
    }
}
