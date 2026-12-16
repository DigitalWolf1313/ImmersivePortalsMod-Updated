package qouteall.imm_ptl.core.mixin.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.ducks.IEParticleTickStamp;
import qouteall.imm_ptl.core.teleportation.ParticleTeleportation;

@SuppressWarnings("resource")
@Mixin(ParticleEngine.class)
public class MixinParticleEngine implements IEParticleManager {
    @Shadow
    protected ClientLevel level;
    
    // The hooks of render are in the platform mixins, because NeoForge renders in a different overload.
    
    // a lava ember particle can generate a smoke particle during ticking
    // avoid generating the particle into the wrong dimension
    @Inject(method = "Lnet/minecraft/client/particle/ParticleEngine;tickParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void onTickParticle(Particle particle, CallbackInfo ci) {
        // A particle that crossed a portal during this tick would tick again in the world it entered.
        int guiTick = Minecraft.getInstance().gui.getGuiTicks();
        IEParticleTickStamp stamp = (IEParticleTickStamp) particle;
        if (stamp.portal_getLastTickStamp() == guiTick) {
            ci.cancel();
            return;
        }
        if (((IEParticle) particle).portal_getWorld() == Minecraft.getInstance().level) {
            stamp.portal_setLastTickStamp(guiTick);
        }
        
        if (((IEParticle) particle).portal_getWorld() != Minecraft.getInstance().level) {
            ci.cancel();
        }
    }
    
    // Particles that move through portals look up the portals of the world that is being ticked.
    @Inject(method = "tick", at = @At("HEAD"))
    private void onBeginTick(CallbackInfo ci) {
        if (level != null) {
            ParticleTeleportation.refresh(level);
        }
    }
    
    @Override
    public void ip_setWorld(ClientLevel world_) {
        level = world_;
    }
    
}
