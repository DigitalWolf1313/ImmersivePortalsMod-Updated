package qouteall.imm_ptl.core.collision;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.q_misc_util.my_util.LimitedLogger;

/**
 * The client-only parts of CollisionHelper.
 * They are separate because CollisionHelper is also loaded on dedicated servers.
 */
@Environment(EnvType.CLIENT)
public final class ClientCollisionHelper {
    private static final LimitedLogger limitedLogger = new LimitedLogger(20);
    
    private static boolean thisTickStagnate = false;
    private static boolean lastTickStagnate = false;
    
    private ClientCollisionHelper() {
    }
    
    public static void init() {
        IPGlobal.POST_CLIENT_TICK_EVENT.register(ClientCollisionHelper::tick);
    }
    
    public static void tick() {
        updateCollidingStatus();
        
        updateStagnateStatus();
    }
    
    private static void updateCollidingStatus() {
        if (ClientWorldLoader.getIsInitialized()) {
            for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                CollisionHelper.updateCollidingPortalForWorld(world, 0);
            }
        }
    }
    
    public static void informStagnant() {
        thisTickStagnate = true;
        limitedLogger.log("client movement stagnated");
    }
    
    private static void updateStagnateStatus() {
        if (thisTickStagnate && lastTickStagnate) {
            Minecraft.getInstance().gui.hud.setOverlayMessage(
                Component.translatable("imm_ptl.stagnate_movement"),
                false
            );
        }
        else if (!thisTickStagnate && lastTickStagnate) {
            Minecraft.getInstance().gui.hud.setOverlayMessage(
                Component.literal(""),
                false
            );
        }
        
        lastTickStagnate = thisTickStagnate;
        thisTickStagnate = false;
    }
}
