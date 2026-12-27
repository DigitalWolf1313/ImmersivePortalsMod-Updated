package qouteall.imm_ptl.core.mob_ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.mixin.common.mob_ai.IEEntity_Projection;
import qouteall.imm_ptl.core.portal.Portal;

/**
 * Temporarily moves an entity to where it appears from the other side of a portal.
 * Only fields are written, so entity sections, tracking and chunk loading never see the change.
 */
final class PortalProjection {
    final Entity entity;
    final Portal portal;
    
    /**
     * True moves an entity on the destination side to the portal's side.
     * False moves an entity on the portal's side to the destination side.
     */
    final boolean toPortalSide;
    
    boolean canSee;
    boolean applied;
    
    private Level realLevel;
    private Vec3 realPos;
    private BlockPos realBlockPos;
    private AABB realBox;
    private float realYRot;
    private float realHeadYRot;
    
    PortalProjection(Entity entity, Portal portal, boolean toPortalSide) {
        this.entity = entity;
        this.portal = portal;
        this.toPortalSide = toPortalSide;
    }
    
    void apply() {
        if (applied) {
            return;
        }
        applied = true;
        
        realLevel = entity.level();
        realPos = entity.position();
        realBlockPos = entity.blockPosition();
        realBox = entity.getBoundingBox();
        realYRot = entity.getYRot();
        realHeadYRot = entity.getYHeadRot();
        
        // The center is mapped, so rotating portals keep the box around the same spot.
        Vec3 halfHeight = new Vec3(0, realBox.getYsize() / 2, 0);
        Vec3 center = realPos.add(halfHeight);
        Vec3 mappedCenter = toPortalSide ?
            portal.inverseTransformPoint(center) : portal.transformPoint(center);
        Vec3 newPos = mappedCenter.subtract(halfHeight);
        
        IEEntity_Projection fields = (IEEntity_Projection) entity;
        fields.ip_setLevelField(toPortalSide ? portal.level() : portal.getDestinationWorld());
        fields.ip_setPositionField(newPos);
        fields.ip_setBlockPositionField(BlockPos.containing(newPos));
        fields.ip_setBoundingBoxField(realBox.move(newPos.subtract(realPos)));
        fields.ip_setDeltaMovementField(mapVector(entity.getDeltaMovement(), toPortalSide));
        
        if (portal.getRotation() != null) {
            entity.setYRot(mapYaw(realYRot));
            entity.setYHeadRot(mapYaw(realHeadYRot));
        }
    }
    
    /** Velocity changes that happened while projected, such as knockback, are mapped back. */
    void revert() {
        if (!applied) {
            return;
        }
        applied = false;
        
        IEEntity_Projection fields = (IEEntity_Projection) entity;
        fields.ip_setLevelField(realLevel);
        fields.ip_setPositionField(realPos);
        fields.ip_setBlockPositionField(realBlockPos);
        fields.ip_setBoundingBoxField(realBox);
        fields.ip_setDeltaMovementField(mapVector(entity.getDeltaMovement(), !toPortalSide));
        
        if (portal.getRotation() != null) {
            entity.setYRot(realYRot);
            entity.setYHeadRot(realHeadYRot);
        }
    }
    
    private Vec3 mapVector(Vec3 vector, boolean towardPortalSide) {
        return towardPortalSide ?
            portal.inverseTransformLocalVecNonScale(vector) : portal.transformLocalVecNonScale(vector);
    }
    
    private float mapYaw(float yaw) {
        Vec3 look = mapVector(Vec3.directionFromRotation(0, yaw), toPortalSide);
        return (float) Math.toDegrees(Math.atan2(-look.x, look.z));
    }
}
