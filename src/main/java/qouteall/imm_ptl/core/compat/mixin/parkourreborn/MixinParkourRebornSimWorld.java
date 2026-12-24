package qouteall.imm_ptl.core.compat.mixin.parkourreborn;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.ducks.IEEntity;

/**
 * Parkour Reborn simulates movement itself and then sets the player position,
 * so it never goes through the portal collision in vanilla entity movement.
 * Without this the blocks behind a portal stay solid and block the player from entering it.
 */
@Pseudo
@Mixin(targets = "play.parkourreborn.core.movement.MinecraftSimWorld", remap = false)
public abstract class MixinParkourRebornSimWorld {
    @Shadow
    private Level level;
    
    @Shadow
    private Entity entity;
    
    // Parkour Reborn only rebinds the level when the player object changes.
    // A portal teleport changes the level of the same player object, so the bound level would stay stale.
    // The stale level has no loaded blocks at the new position, which removes all collision.
    @Inject(
        method = {"collectOrientedBoxes", "collectBoxes", "padBelow", "bounciness"},
        at = @At("HEAD")
    )
    private void ip$syncLevelWithEntity(CallbackInfo ci) {
        if (entity != null && level != entity.level()) {
            level = entity.level();
        }
    }
    
    @Redirect(
        method = "collectBoxes",
        at = @At(
            value = "INVOKE",
            target = "getBlockCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;"
        )
    )
    private Iterable<VoxelShape> ip$excludePortalBlockCollisions(Level level, Entity entity, AABB area) {
        PortalCollisionHandler handler = ((IEEntity) entity).ip_getPortalCollisionHandler();
        
        if (handler == null || !handler.hasCollisionEntry()) {
            return level.getBlockCollisions(entity, area);
        }
        
        return handler.getBlockCollisionsThisSide(entity, area);
    }
}
