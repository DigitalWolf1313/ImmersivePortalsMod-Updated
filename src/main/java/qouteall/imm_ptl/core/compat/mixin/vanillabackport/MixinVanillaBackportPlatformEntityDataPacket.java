package qouteall.imm_ptl.core.compat.mixin.vanillabackport;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Platform's entity data packet must resolve the entity in the client world that is currently being processed. */
@Pseudo
@Mixin(targets = "com.blackgear.platform.core.network.packets.ClientboundEntityDataPacket$Handler", remap = false)
public class MixinVanillaBackportPlatformEntityDataPacket {
    @Group(name = "world", min = 1)
    @Redirect(method = "lambda$handle$2", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntity(I)Lnet/minecraft/world/entity/Entity;", remap = false), remap = false, require = 0)
    private static Entity ip_getEntityInRedirectedWorld(Level level, int id) {
        return Minecraft.getInstance().level.getEntity(id);
    }
    
    @Group(name = "world", min = 1)
    @Redirect(method = "lambda$handle$2", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_1937;method_8469(I)Lnet/minecraft/class_1297;", remap = false), remap = false, require = 0)
    private static Entity ip_getEntityInRedirectedWorldProduction(Level level, int id) {
        return Minecraft.getInstance().level.getEntity(id);
    }
}