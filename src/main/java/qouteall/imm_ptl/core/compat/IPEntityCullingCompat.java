package qouteall.imm_ptl.core.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/**
 * Entity Culling only computes visibility from the player's camera, in the player's dimension.
 * Its results are ignored wherever that viewpoint does not apply.
 */
public class IPEntityCullingCompat {
    private static int forcedVisibleDepth = 0;
    
    /**
     * Used around entity extraction that draws an entity away from its real position.
     * Must be paired with {@link #endForcedVisible()}.
     */
    public static void beginForcedVisible() {
        forcedVisibleDepth++;
    }
    
    public static void endForcedVisible() {
        forcedVisibleDepth--;
    }
    
    public static boolean shouldIgnoreCulling(Object cullable) {
        if (forcedVisibleDepth > 0 || PortalRendering.isRendering() || WorldRenderInfo.isRendering()) {
            return true;
        }
        
        // The culling results of other dimensions are never updated.
        Level level = null;
        if (cullable instanceof Entity entity) {
            level = entity.level();
        }
        else if (cullable instanceof BlockEntity blockEntity) {
            level = blockEntity.getLevel();
        }
        
        var player = Minecraft.getInstance().player;
        return level != null && player != null && level != player.level();
    }
}
