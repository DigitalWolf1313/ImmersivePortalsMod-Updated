package qouteall.imm_ptl.core.compat;

import com.moigferdsrte.gravitychanger.attributes.DirectionalAttribute;
import com.moigferdsrte.gravitychanger.client.GravityRotationAnimation;
import com.moigferdsrte.gravitychanger.init.ModAttributes;
import com.moigferdsrte.gravitychanger.util.GravityDirectionUtil;
import com.moigferdsrte.gravitychanger.util.RotationUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.McHelper;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.lang.reflect.Field;
import java.util.List;

public class GravityChangerInterface {
    public static Invoker invoker = new Invoker();
    
    public static class Invoker {
        public boolean isGravityChangerPresent() {
            return false;
        }
        
        public Vec3 getEyeOffset(Entity entity) {
            return new Vec3(0, entity.getEyeHeight(), 0);
        }
        
        public Direction getGravityDirection(Entity entity) {
            return Direction.DOWN;
        }
        
        public Direction getBaseGravityDirection(Entity entity) {
            return Direction.DOWN;
        }
        
        public void setClientPlayerGravityDirection(Player player, Direction direction) {
            warnGravityChangerNotPresent();
        }
        
        public void setBaseGravityDirectionServer(Entity entity, Direction direction) {
            // nothing
        }
        
        @Nullable
        public DQuaternion getExtraCameraRotation(Direction gravityDirection) {
            return null;
        }
        
        public Vec3 getWorldVelocity(Entity entity) {
            return entity.getDeltaMovement();
        }
        
        public void setWorldVelocity(Entity entity, Vec3 newVelocity) {
            entity.setDeltaMovement(newVelocity);
        }
        
        public Vec3 transformPlayerToWorld(Direction gravity, Vec3 vec3d) {
            return vec3d;
        }
        
        public Vec3 transformWorldToPlayer(Direction gravity, Vec3 vec3d) {
            return vec3d;
        }
        
        public Direction transformDirPlayerToWorld(Direction gravity, Direction direction) {
            return direction;
        }
        
        public Direction transformDirWorldToPlayer(Direction gravity, Direction direction) {
            return direction;
        }
    }
    
    private static boolean warned = false;
    
    @Environment(EnvType.CLIENT)
    private static void warnGravityChangerNotPresent() {
        if (!warned) {
            warned = true;
            CHelper.printChat(Component.translatable("imm_ptl.missing_gravity_changer")
                .append(McHelper.getLinkText("https://modrinth.com/mod/gravity-changer-unofficial-port"))
            );
        }
    }
    
    /**
     * Entity velocity is already in world space, so the velocity methods keep their defaults.
     */
    public static class OnGravityChangerPresent extends Invoker {
        private static Field rotationAnimationField;
        private static boolean rotationAnimationUnavailable;
        
        @Override
        public boolean isGravityChangerPresent() {
            return true;
        }
        
        @Override
        public Vec3 getEyeOffset(Entity entity) {
            return RotationUtil.vecPlayerToWorld(0.0, entity.getEyeHeight(), 0.0, getGravityDirection(entity));
        }
        
        @Override
        public Direction getGravityDirection(Entity entity) {
            return GravityDirectionUtil.getGravityDirection(entity);
        }
        
        @Override
        public Direction getBaseGravityDirection(Entity entity) {
            if (entity instanceof LivingEntity livingEntity) {
                AttributeInstance attribute = livingEntity.getAttribute(ModAttributes.GRAVITY_DIRECTION);
                if (attribute != null) {
                    return DirectionalAttribute.toDirection(attribute.getBaseValue());
                }
            }
            
            return Direction.DOWN;
        }
        
        @Override
        public void setBaseGravityDirectionServer(Entity entity, Direction direction) {
            if (!(entity instanceof LivingEntity livingEntity)) {
                return;
            }
            
            boolean changed = GravityDirectionUtil.setGravityDirection(livingEntity, direction);
            
            // Resends the direction even when it is unchanged.
            // The client may have switched gravity before the server rejected the teleportation.
            if (!changed && entity instanceof ServerPlayer serverPlayer) {
                AttributeInstance attribute = serverPlayer.getAttribute(ModAttributes.GRAVITY_DIRECTION);
                if (attribute != null) {
                    serverPlayer.connection.send(
                        new ClientboundUpdateAttributesPacket(serverPlayer.getId(), List.of(attribute))
                    );
                }
            }
        }
        
        @Override
        public void setClientPlayerGravityDirection(Player player, Direction direction) {
            setClientPlayerGravityDirectionClientOnly(player, direction);
        }
        
        @Environment(EnvType.CLIENT)
        private void setClientPlayerGravityDirectionClientOnly(
            Player player, Direction direction
        ) {
            Validate.isTrue(Minecraft.getInstance().isSameThread());
            
            GravityDirectionUtil.setGravityDirection(player, direction);
            
            // The gravity rotation is applied without animation.
            // IP animates the camera itself after a portal teleportation.
            GravityRotationAnimation animation = getRotationAnimation(player);
            if (animation != null) {
                animation.forceSet(direction, System.nanoTime());
            }
        }
        
        /**
         * Reads the animation through reflection, since the mod has no accessor for it.
         * Returns null when the field cannot be read.
         */
        @Nullable
        private static GravityRotationAnimation getRotationAnimation(Entity entity) {
            if (rotationAnimationUnavailable) {
                return null;
            }
            
            try {
                if (rotationAnimationField == null) {
                    Field field = Entity.class.getDeclaredField("gravitychanger$gravityRotationAnimation");
                    field.setAccessible(true);
                    rotationAnimationField = field;
                }
                
                return (GravityRotationAnimation) rotationAnimationField.get(entity);
            }
            catch (ReflectiveOperationException | RuntimeException e) {
                rotationAnimationUnavailable = true;
                Helper.err("Cannot access the Gravity Changer rotation animation: " + e);
                return null;
            }
        }
        
        @Nullable
        @Override
        public DQuaternion getExtraCameraRotation(Direction gravityDirection) {
            if (gravityDirection == Direction.DOWN) {
                return null;
            }
            
            return DQuaternion.fromMcQuaternion(RotationUtil.getWorldRotationQuaternion(gravityDirection));
        }
        
        @Override
        public Vec3 transformPlayerToWorld(Direction gravity, Vec3 vec3d) {
            return RotationUtil.vecPlayerToWorld(vec3d, gravity);
        }
        
        @Override
        public Vec3 transformWorldToPlayer(Direction gravity, Vec3 vec3d) {
            return RotationUtil.vecWorldToPlayer(vec3d, gravity);
        }
        
        @Override
        public Direction transformDirPlayerToWorld(Direction gravity, Direction direction) {
            return nearestDirection(RotationUtil.vecPlayerToWorld(unitVec(direction), gravity));
        }
        
        @Override
        public Direction transformDirWorldToPlayer(Direction gravity, Direction direction) {
            return nearestDirection(RotationUtil.vecWorldToPlayer(unitVec(direction), gravity));
        }
        
        private static Vec3 unitVec(Direction direction) {
            return Vec3.atLowerCornerOf(direction.getUnitVec3i());
        }
        
        private static Direction nearestDirection(Vec3 vec) {
            return Direction.getNearest(
                (int) Math.round(vec.x), (int) Math.round(vec.y), (int) Math.round(vec.z), Direction.DOWN
            );
        }
    }
}
