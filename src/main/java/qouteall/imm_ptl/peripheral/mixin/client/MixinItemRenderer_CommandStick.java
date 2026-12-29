package qouteall.imm_ptl.peripheral.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ItemModelShaper;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.peripheral.CommandStickItem;

@Mixin(ItemRenderer.class)
public class MixinItemRenderer_CommandStick {
    @Shadow
    @Final
    private ItemModelShaper itemModelShaper;
    
    // Model overrides apply everywhere, but a held command stick keeps its normal model.
    @ModifyVariable(
        method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
        at = @At("HEAD"),
        argsOnly = true
    )
    private BakedModel ip_useStickModelInHand(
        BakedModel model,
        @Local(argsOnly = true) ItemStack stack,
        @Local(argsOnly = true) ItemDisplayContext context
    ) {
        if (stack.getItem() != CommandStickItem.instance ||
            context == ItemDisplayContext.GUI ||
            context == ItemDisplayContext.GROUND ||
            context == ItemDisplayContext.FIXED
        ) {
            return model;
        }
        return itemModelShaper.getItemModel(stack);
    }
}
