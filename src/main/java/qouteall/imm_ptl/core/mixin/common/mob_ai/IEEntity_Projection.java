package qouteall.imm_ptl.core.mixin.common.mob_ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Raw field writes that skip the entity section and tracking callbacks. */
@Mixin(Entity.class)
public interface IEEntity_Projection {
    @Accessor("level")
    void ip_setLevelField(Level level);
    
    @Accessor("position")
    void ip_setPositionField(Vec3 position);
    
    @Accessor("blockPosition")
    void ip_setBlockPositionField(BlockPos blockPosition);
    
    @Accessor("bb")
    void ip_setBoundingBoxField(AABB boundingBox);
    
    @Accessor("deltaMovement")
    void ip_setDeltaMovementField(Vec3 deltaMovement);
}
