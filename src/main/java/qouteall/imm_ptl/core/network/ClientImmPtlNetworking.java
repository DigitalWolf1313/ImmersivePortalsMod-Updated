package qouteall.imm_ptl.core.network;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.network.ImmPtlNetworking.PortalSyncPacket;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.Objects;
import java.util.UUID;

/**
 * The client-only parts of ImmPtlNetworking.
 * They are separate because ImmPtlNetworking is also loaded on dedicated servers.
 */
@Environment(EnvType.CLIENT)
public final class ClientImmPtlNetworking {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    private ClientImmPtlNetworking() {
    }
    
    /**
     * {@link ClientPacketListener#handleAddEntity(ClientboundAddEntityPacket)}
     */
    public static void handlePortalSync(PortalSyncPacket packet) {
        int id = packet.id();
        UUID uuid = packet.uuid();
        EntityType<?> entityType = packet.entityType();
        int dimensionId = packet.dimensionId();
        double x = packet.x();
        double y = packet.y();
        double z = packet.z();
        CompoundTag extraData = packet.extraData();
        
//            Helper.LOGGER.info("PortalSyncPacket handle {}", RenderStates.frameIndex);
        
        ResourceKey<Level> dimension = PortalAPI.clientIntToDimKey(dimensionId);
        ClientLevel world = ClientWorldLoader.getWorld(dimension);
        
        Entity existing = world.getEntity(id);
        
        if (existing instanceof Portal existingPortal) {
            // update existing portal (handles default animation)
            if (!Objects.equals(existingPortal.getUUID(), uuid)) {
                LOGGER.error("UUID mismatch when syncing portal {} {}", existingPortal, uuid);
                return;
            }
            
            if (existingPortal.getType() != entityType) {
                LOGGER.error(
                    "Entity type mismatch when syncing portal {} {}", existingPortal, entityType
                );
                return;
            }
            
            existingPortal.acceptDataSync(new Vec3(x, y, z), extraData);
        }
        else {
            // spawn new portal
            Entity entity = entityType.create(world, EntitySpawnReason.COMMAND);
            Validate.notNull(entity, "Entity type is null");
            
            if (!(entity instanceof Portal portal)) {
                LOGGER.error("Spawned entity is not a portal. {} {}", entity, entityType);
                return;
            }
            
            entity.setId(id);
            entity.setUUID(uuid);
            entity.syncPacketPositionCodec(x, y, z);
            entity.snapTo(x, y, z);
            
            portal.readPortalDataFromNbt(extraData);
            
            world.addEntity(entity);
            
            ClientWorldLoader.getWorld(portal.getDestDim());
            Portal.CLIENT_PORTAL_SPAWN_EVENT.invoker().accept(portal);
            
            if (IPGlobal.clientPortalLoadDebug) {
                LOGGER.info("Portal loaded to client {}", portal);
            }
        }
    }
}
