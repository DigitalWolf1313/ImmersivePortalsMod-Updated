package qouteall.imm_ptl.peripheral.mixin.client.portal_wand;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.peripheral.wand.ClientPortalWandItem;
import qouteall.imm_ptl.peripheral.wand.PortalWandItem;
import qouteall.imm_ptl.peripheral.wand.WandLineBuffer;

@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_PortalWand {
    // The portal wand markings are submitted as custom line geometry, right before the gizmos.
    @Inject(
        method = "submitFeatures",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;finalizeGizmoCollection()V"
        )
    )
    private void ip_renderPortalWand(
        LevelRenderState levelRenderState, SubmitNodeCollector collector, boolean renderOutline, CallbackInfo ci,
        @Local(ordinal = 0) PoseStack poseStack
    ) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        
        ItemStack itemStack = player.getMainHandItem();
        
        if (itemStack.getItem() == PortalWandItem.instance) {
            Vec3 cameraPos = levelRenderState.cameraRenderState.pos;
            WandLineBuffer buffer = new WandLineBuffer();
            ClientPortalWandItem.render(
                player, itemStack, poseStack, buffer, cameraPos.x, cameraPos.y, cameraPos.z
            );
            if (!buffer.isEmpty()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, consumer) -> buffer.replay(consumer));
            }
        }
    }
}
