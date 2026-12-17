package qouteall.imm_ptl.peripheral.wand;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.peripheral.wand.PortalWandItem.Mode;
import qouteall.q_misc_util.platform.event.ClientTickEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The client-only part of PortalWandItem.
 * It is separate because PortalWandItem is also loaded on dedicated servers.
 */
@Environment(EnvType.CLIENT)
public final class ClientPortalWandItem {
    private ClientPortalWandItem() {
    }
    
    public static void init() {
        PortalWandKeys.init();
        
        ClientTickEvents.START_CLIENT_TICK.register(client -> ClientPortalWandPortalAnimate.tick());
        
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null) {
                ItemStack itemStack = client.player.getMainHandItem();
                if (itemStack.getItem() == PortalWandItem.instance) {
                    updateDisplay(itemStack);
                }
                else {
                    ClientPortalWandPortalCreation.clearCursorPointing();
                }
            }
            ClientPortalWandPortalDrag.tick();
        });
        
        IPCGlobal.CLIENT_EXIT_EVENT.register(ClientPortalWandPortalCreation::reset);
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(ClientPortalWandPortalDrag::reset);
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(ClientPortalWandPortalCopy::reset);
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(ClientPortalWandPortalAnimate::reset);
    }
    
    public static void onLeftClick(LocalPlayer player, ItemStack itemStack) {
        if (player.isShiftKeyDown()) {
            Mode shiftMode = itemStack.getOrDefault(PortalWandItem.COMPONENT_TYPE, Mode.FALLBACK);
            if (shiftMode == Mode.ANIMATE_PORTAL && ClientPortalWandPortalAnimate.isActive()) {
                ClientPortalWandPortalAnimate.removeSelectedKeyframe();
            }
            else {
                showSettings(player);
            }
        }
        else {
            Mode mode = itemStack.getOrDefault(PortalWandItem.COMPONENT_TYPE, Mode.FALLBACK);
            
            switch (mode) {
                case CREATE_PORTAL -> {
                    ClientPortalWandPortalCreation.onLeftClick();
                }
                case DRAG_PORTAL -> {
                    ClientPortalWandPortalDrag.onLeftClick();
                }
                case COPY_PORTAL -> {
                    ClientPortalWandPortalCopy.onLeftClick();
                }
                case ANIMATE_PORTAL -> {
                    ClientPortalWandPortalDrag.onLeftClick();
                }
            }
        }
    }
    
    public static void onUse(Mode mode) {
        switch (mode) {
            case CREATE_PORTAL -> {
                ClientPortalWandPortalCreation.onRightClick();
            }
            case DRAG_PORTAL -> {
                ClientPortalWandPortalDrag.onRightClick();
            }
            case COPY_PORTAL -> {
                ClientPortalWandPortalCopy.onRightClick();
            }
            case ANIMATE_PORTAL -> {
                ClientPortalWandPortalAnimate.onRightClick();
            }
        }
    }
    
    public static void onShiftUse(Mode mode) {
        if (mode == Mode.ANIMATE_PORTAL && ClientPortalWandPortalAnimate.isActive()) {
            ClientPortalWandPortalAnimate.onShiftRightClick();
        }
    }
    
    public static void appendTooltip(Consumer<Component> tooltip) {
        tooltip.accept(Component.translatable(
            "imm_ptl.wand.item_desc_1",
            Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage(),
            Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage()
        ));
        tooltip.accept(Component.translatable(
            "imm_ptl.wand.item_desc_2",
            Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage(),
            Minecraft.getInstance().options.keyAttack.getTranslatedKeyMessage()
        ));
    }
    
    public static void showSettings(Player player) {
        player.sendSystemMessage(Component.translatable("imm_ptl.wand.settings_1"));
        player.sendSystemMessage(Component.translatable("imm_ptl.wand.settings_alignment"));
        
        int[] alignments = new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 16, 32, 64};
        
        List<MutableComponent> alignmentSettingTexts = new ArrayList<>();
        for (int alignment : alignments) {
            MutableComponent textWithCommand = IPMcHelper.getTextWithCommand(
                Component.literal("1/" + alignment),
                "/imm_ptl_client_debug wand set_cursor_alignment " + alignment
            );
            alignmentSettingTexts.add(textWithCommand);
        }
        
        alignmentSettingTexts.add(IPMcHelper.getTextWithCommand(
            Component.translatable("imm_ptl.wand.no_alignment"),
            "/imm_ptl_client_debug wand set_cursor_alignment 0"
        ));
        
        player.sendSystemMessage(alignmentSettingTexts.stream().reduce(Component.literal(""), (a, b) -> a.append(" ").append(b)));
        
        player.sendSystemMessage(Component.translatable(
            "imm_ptl.wand.settings_2", Minecraft.getInstance().options.keyChat.getTranslatedKeyMessage()
        ));
    }
    
    private static void updateDisplay(ItemStack itemStack) {
        Mode mode = itemStack.getOrDefault(PortalWandItem.COMPONENT_TYPE, Mode.FALLBACK);
        
        switch (mode) {
            case CREATE_PORTAL -> ClientPortalWandPortalCreation.updateDisplay();
            case DRAG_PORTAL -> ClientPortalWandPortalDrag.updateDisplay();
            case COPY_PORTAL -> ClientPortalWandPortalCopy.updateDisplay();
            case ANIMATE_PORTAL -> ClientPortalWandPortalAnimate.updateDisplay();
        }
    }
    
    public static void render(
        LocalPlayer player, ItemStack itemStack, PoseStack poseStack, MultiBufferSource.BufferSource bufferSource,
        double camX, double camY, double camZ
    ) {
        Mode mode = itemStack.getOrDefault(PortalWandItem.COMPONENT_TYPE, Mode.FALLBACK);
        
        switch (mode) {
            case CREATE_PORTAL -> ClientPortalWandPortalCreation.render(
                poseStack, bufferSource, camX, camY, camZ
            );
            case DRAG_PORTAL -> ClientPortalWandPortalDrag.render(
                poseStack, bufferSource, camX, camY, camZ
            );
            case COPY_PORTAL -> ClientPortalWandPortalCopy.render(
                poseStack, bufferSource, camX, camY, camZ
            );
            case ANIMATE_PORTAL -> ClientPortalWandPortalAnimate.render(
                poseStack, bufferSource, camX, camY, camZ
            );
        }
    }
}
