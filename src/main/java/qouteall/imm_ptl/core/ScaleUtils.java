package qouteall.imm_ptl.core;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.imm_ptl.core.portal.Portal;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleTypes;

@SuppressWarnings({"resource", "JavadocReference", "DanglingJavadoc"})
public class ScaleUtils {
    
    /**
     * It's the id of attribute modifier of scale.
     */
    public static final ResourceLocation IPORTAL_SCALING =
        new ResourceLocation("iportal", "scaling");
    
    @Environment(EnvType.CLIENT)
    public static void onClientPlayerTeleported(Portal portal) {
        if (portal.hasScaling() && portal.isTeleportChangesScale()) {
            Minecraft client = Minecraft.getInstance();
            
            LocalPlayer player = client.player;
            
            Validate.notNull(player, "Player is null");
            
            doScalingForEntity(player, portal);
            
            IECamera camera = (IECamera) client.gameRenderer.getMainCamera();
            camera.ip_setCameraY(
                ((float) (camera.ip_getCameraY() * portal.getScaling())),
                ((float) (camera.ip_getLastCameraY() * portal.getScaling()))
            );
        }
    }
    
    public static void onServerEntityTeleported(Entity entity, Portal portal) {
        if (portal.hasScaling() && portal.isTeleportChangesScale()) {
            doScalingForEntity(entity, portal);
            
            if (entity.getVehicle() != null) {
                doScalingForEntity(entity.getVehicle(), portal);
            }
        }
    }
    
    public static @Nullable AttributeInstance getScaleAttr(Entity entity) {
        if (entity instanceof LivingEntity livingEntity) {
            return null;
        }
        return null;
    }
    
    private static boolean isPehkuiLoaded() {
        return O_O.getIsPehkuiPresent();
    }
    
    private static double getPehkuiScale(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return 1.0;
        }
        return ScaleTypes.BASE.getScaleData(entity).getScale();
    }
    
    private static double getPehkuiBaseScale(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return 1.0;
        }
        return ScaleTypes.BASE.getScaleData(entity).getBaseScale();
    }
    
    private static double getPehkuiIPortalScaling(Entity entity) {
        return getPehkuiScale(entity);
    }
    
    private static void setPehkuiBaseScale(Entity entity, double scale) {
        if (!(entity instanceof LivingEntity)) {
            return;
        }
        ScaleData scaleData = ScaleTypes.BASE.getScaleData(entity);
        scaleData.setScale((float) scale);
        entity.refreshDimensions();
    }
    
    private static double getPehkuiThirdPersonScale(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return 1.0;
        }
        return ScaleTypes.THIRD_PERSON.getScaleData(entity).getScale();
    }
    
    private static double getPehkuiBlockReachScale(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return 1.0;
        }
        return ScaleTypes.BLOCK_REACH.getScaleData(entity).getScale();
    }
    
    private static double getPehkuiMotionScale(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return 1.0;
        }
        return ScaleTypes.MOTION.getScaleData(entity).getScale();
    }
    
    private static void setPehkuiIPortalScaling(Entity entity, double newScale) {
        if (!(entity instanceof LivingEntity)) {
            return;
        }
        ScaleData scaleData = ScaleTypes.BASE.getScaleData(entity);
        if (Math.abs(newScale - 1.0) < 0.0001) {
            scaleData.setScale(1.0F);
            entity.refreshDimensions();
            return;
        }
        scaleData.setScale((float) newScale);
        entity.refreshDimensions();
    }
    
    public static double getScale(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiScale(entity);
        }
        return 1.0;
    }
    
    public static double getBaseScale(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiBaseScale(entity);
        }
        return 1.0;
    }
    
    public static double getIPortalScaling(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiIPortalScaling(entity);
        }
        return 1;
    }
    
    public static void setIPortalScaling(Entity entity, double newScale) {
        if (isPehkuiLoaded()) {
            setPehkuiIPortalScaling(entity, newScale);
            return;
        }

    }
    
    public static void setBaseScale(Entity entity, double scale) {
        if (isPehkuiLoaded()) {
            setPehkuiBaseScale(entity, scale);
            return;
        }

    }
    
    public static double computeThirdPersonScale(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiThirdPersonScale(entity);
        }
        return getScale(entity);
    }
    
    public static double computeBlockReachScale(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiBlockReachScale(entity);
        }
        return getScale(entity);
    }
    
    public static double computeMotionScale(Entity entity) {
        if (isPehkuiLoaded()) {
            return getPehkuiMotionScale(entity);
        }
        return getScale(entity);
    }
    
    private static void doScalingForEntity(Entity entity, Portal portal) {
        Vec3 eyePos = McHelper.getEyePos(entity);
        Vec3 lastTickEyePos = McHelper.getLastTickEyePos(entity);
        
        double oldScale = ScaleUtils.getIPortalScaling(entity);
        double newScale = transformScale(portal, oldScale);
        
        if (!entity.level().isClientSide && isScaleIllegal(newScale)) {
            newScale = 1;
            entity.sendSystemMessage(
                Component.literal("Scale out of range")
            );
        }
        
        ScaleUtils.setIPortalScaling(entity, newScale);
        
        if (!entity.level().isClientSide) {
            McHelper.setEyePos(entity, eyePos, lastTickEyePos);
            McHelper.updateBoundingBox(entity);
        }
        else {
            McHelper.setEyePos(entity, eyePos, lastTickEyePos);
            McHelper.updateBoundingBox(entity);
        }
    }
    
    private static double transformScale(Portal portal, double oldScale) {
        double result = (double) (oldScale * portal.getScaling());
        
        // avoid deviation accumulating
        if (Math.abs(result - 1.0) < 0.0001) {
            result = 1;
        }
        
        return result;
    }
    
    private static boolean isScaleIllegal(double scale) {
        return (scale > IPGlobal.scaleLimit) || (scale < (1.0 / (IPGlobal.scaleLimit * 2)));
    }
    
}
