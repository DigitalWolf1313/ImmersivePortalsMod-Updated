package qouteall.imm_ptl.peripheral.wand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.mc_utils.WireRenderingHelper;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.Random;
import java.util.UUID;

/**
 * The client-only helpers of the portal wand.
 * They are separate from WandUtil because WandUtil is also loaded on dedicated servers.
 */
@Environment(EnvType.CLIENT)
public final class ClientWandUtil {
    private ClientWandUtil() {
    }
    
    @Nullable
    public static Portal getClientPortalByUUID(UUID portalId) {
        LocalPlayer player = Minecraft.getInstance().player;
        
        if (player == null) {
            return null;
        }
    
        Level world = player.level();
    
        return WandUtil.getPortalByUUID(world, portalId);
    }
    
    /**
     * Searches the player's dimension first and then the other loaded client dimensions.
     * A portal can be in another dimension than the player, for example the far side of a cross-dimension portal.
     */
    @Nullable
    public static Portal getClientPortalByUUIDInAnyWorld(UUID portalId) {
        Portal portal = getClientPortalByUUID(portalId);
        if (portal != null) {
            return portal;
        }
        
        for (ClientLevel level : ClientWorldLoader.getClientWorlds()) {
            portal = WandUtil.getPortalByUUID(level, portalId);
            if (portal != null) {
                return portal;
            }
        }
        
        return null;
    }
    
    public static void renderPortalAreaGridNew(
        VertexConsumer vertexConsumer, Vec3 cameraPos,
        ProtoPortalSide protoPortalSide,
        int color1, int color2, PoseStack matrixStack
    ) {
        int separation = 8;
        
        Vec3 leftBottom = protoPortalSide.leftBottom;
        Vec3 rightBottom = protoPortalSide.rightBottom;
        Vec3 leftTop = protoPortalSide.leftTop;
        
        Vec3 xAxis = rightBottom.subtract(leftBottom);
        Vec3 yAxis = leftTop.subtract(leftBottom);
        
        Vec3 normal = xAxis.cross(yAxis).normalize();
        
        matrixStack.pushPose();
        matrixStack.translate(
            leftBottom.x - cameraPos.x,
            leftBottom.y - cameraPos.y,
            leftBottom.z - cameraPos.z
        );
        
        Matrix4f matrix = matrixStack.last().pose();
        Matrix3f normalMatrix = matrixStack.last().normal();
        
        // render the outer frame
        WireRenderingHelper.putLine(
            vertexConsumer, color1, matrix, normalMatrix,
            Vec3.ZERO, xAxis
        );
        WireRenderingHelper.putLine(
            vertexConsumer, color1, matrix, normalMatrix,
            yAxis, yAxis.add(xAxis)
        );
        WireRenderingHelper.putLine(
            vertexConsumer, color1, matrix, normalMatrix,
            Vec3.ZERO, yAxis
        );
        WireRenderingHelper.putLine(
            vertexConsumer, color1, matrix, normalMatrix,
            xAxis, yAxis.add(xAxis)
        );
        
        // render the inner grid flow lines
        int flowCount = 3;
        Random random = new Random(color1);
        
        double scaling = 0.994;
        double offset1 = (1 - scaling) / 2;
        double offset2 = -offset1;
        
        for (int cx = 1; cx < separation; cx++) {
            double lx = ((double) cx) / separation;
            WireRenderingHelper.renderFlowLines(
                vertexConsumer,
                new Vec3[]{
                    xAxis.scale(lx * scaling + offset1),
                    xAxis.scale(lx * scaling + offset1).add(yAxis),
                },
                flowCount, color1, 1, matrixStack,
                () -> random.nextInt(10, 100)
            );
    
            WireRenderingHelper.renderFlowLines(
                vertexConsumer,
                new Vec3[]{
                    xAxis.scale(lx * scaling + offset2),
                    xAxis.scale(lx * scaling + offset2).add(yAxis),
                },
                flowCount, color2, -1, matrixStack,
                () -> random.nextInt(10, 100)
            );
        }
        
        for (int cy = 1; cy < separation; cy++) {
            double ly = ((double) cy) / separation;
            WireRenderingHelper.renderFlowLines(
                vertexConsumer,
                new Vec3[]{
                    yAxis.scale(ly * scaling + offset1),
                    yAxis.scale(ly * scaling + offset1).add(xAxis),
                },
                flowCount, color1, 1, matrixStack,
                () -> random.nextInt(10, 100)
            );
    
            WireRenderingHelper.renderFlowLines(
                vertexConsumer,
                new Vec3[]{
                    yAxis.scale(ly * scaling + offset2),
                    yAxis.scale(ly * scaling + offset2).add(xAxis),
                },
                flowCount, color2, -1, matrixStack,
                () -> random.nextInt(10, 100)
            );
        }
        
        matrixStack.popPose();
    }
    
    public static void renderPortalAreaGrid(
        VertexConsumer vertexConsumer, Vec3 cameraPos,
        ProtoPortalSide protoPortalSide,
        int color, PoseStack matrixStack
    ) {
        int separation = 8;
        
        Vec3 leftBottom = protoPortalSide.leftBottom;
        Vec3 rightBottom = protoPortalSide.rightBottom;
        Vec3 leftTop = protoPortalSide.leftTop;
        
        Vec3 xAxis = rightBottom.subtract(leftBottom);
        Vec3 yAxis = leftTop.subtract(leftBottom);
        
        Vec3 normal = xAxis.cross(yAxis).normalize();
        
        matrixStack.pushPose();
        matrixStack.translate(
            leftBottom.x - cameraPos.x,
            leftBottom.y - cameraPos.y,
            leftBottom.z - cameraPos.z
        );
        
        Matrix4f matrix = matrixStack.last().pose();
        Matrix3f normalMatrix = matrixStack.last().normal();
        
        for (int i = 0; i <= separation; i++) {
            double ratio = (double) i / separation;
            
            Vec3 lineStart = xAxis.scale(ratio);
            Vec3 lineEnd = xAxis.scale(ratio).add(yAxis);
            
            WireRenderingHelper.putLine(vertexConsumer, color, yAxis.normalize(), matrix, normalMatrix, lineStart, lineEnd);
        }
        
        for (int i = 0; i <= separation; i++) {
            double ratio = (double) i / separation;
            
            Vec3 lineStart = yAxis.scale(ratio);
            Vec3 lineEnd = yAxis.scale(ratio).add(xAxis);
            
            WireRenderingHelper.putLine(vertexConsumer, color, xAxis.normalize(), matrix, normalMatrix, lineStart, lineEnd);
        }
        
        matrixStack.popPose();
    }
}
