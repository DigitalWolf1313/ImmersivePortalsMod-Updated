package qouteall.imm_ptl.core.platform_specific;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Mob;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.Helper;

/**
 * The client-only part of RequiemCompat.
 * It is separate because RequiemCompat is also loaded on dedicated servers.
 */
@Environment(EnvType.CLIENT)
public final class ClientRequiemCompat {
    private ClientRequiemCompat() {
    }
    
    public static void onPlayerTeleported() {
        if (!RequiemCompat.getIsRequiemPresent()) {
            return;
        }
        
        LocalPlayer player = Minecraft.getInstance().player;
        Mob possessedEntity = RequiemCompat.getPossessedEntity(player);
        if (possessedEntity != null) {
            if (possessedEntity.level() != player.level()) {
                Helper.LOGGER.info("Move Requiem Possessed Entity at Client");
                ClientTeleportationManager.moveClientEntityAcrossDimension(
                    possessedEntity,
                    ((ClientLevel) player.level()),
                    player.position()
                );
            }
        }
    }
}
