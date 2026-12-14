package qouteall.imm_ptl.core.teleportation;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.function.UnaryOperator;

/**
 * The cape trails a point that vanilla stores in world coordinates.
 * A teleport has to map that point, otherwise the cape swings toward the other side of the portal.
 */
@Environment(EnvType.CLIENT)
final class ClientCapeStateTransfer {
    private ClientCapeStateTransfer() {}
    
    /**
     * Call this after the destination entity has been moved.
     * The source and the destination can be the same entity,
     * so the source positions from before the teleport are passed separately.
     */
    static void transfer(
        Entity source, Entity destination,
        Vec3 sourcePos, Vec3 sourceOldPos, UnaryOperator<Vec3> transformVec
    ) {
        if (!(source instanceof ClientAvatarEntity sourceAvatar
            && destination instanceof ClientAvatarEntity destinationAvatar)
        ) {
            return;
        }
        
        ClientAvatarState from = sourceAvatar.avatarState();
        ClientAvatarState to = destinationAvatar.avatarState();
        
        // Each cloak position keeps its offset from the entity position of the same tick.
        Vec3 cloak = destination.position().add(transformVec.apply(
            new Vec3(from.xCloak, from.yCloak, from.zCloak).subtract(sourcePos)
        ));
        Vec3 oldCloak = new Vec3(destination.xo, destination.yo, destination.zo).add(transformVec.apply(
            new Vec3(from.xCloakO, from.yCloakO, from.zCloakO).subtract(sourceOldPos)
        ));
        
        to.xCloak = cloak.x;
        to.yCloak = cloak.y;
        to.zCloak = cloak.z;
        to.xCloakO = oldCloak.x;
        to.yCloakO = oldCloak.y;
        to.zCloakO = oldCloak.z;
        
        to.deltaMovementOnPreviousTick = transformVec.apply(from.deltaMovementOnPreviousTick);
        to.walkDist = from.walkDist;
        to.walkDistO = from.walkDistO;
        to.bob = from.bob;
        to.bobO = from.bobO;
    }
}
