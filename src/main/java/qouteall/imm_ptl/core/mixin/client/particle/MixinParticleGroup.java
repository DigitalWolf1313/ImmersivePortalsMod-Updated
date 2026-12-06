package qouteall.imm_ptl.core.mixin.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEParticleTickStamp;

@Mixin(ParticleGroup.class)
public class MixinParticleGroup {
    // A lava ember particle can generate a smoke particle during ticking.
    // Only the particles of the world being ticked are ticked, so the new particle is not generated into the wrong dimension.
    @Inject(method = "tickParticle", at = @At("HEAD"), cancellable = true)
    private void onTickParticle(Particle particle, CallbackInfo ci) {
        // A particle that crossed a portal during this tick would tick again in the world it entered.
        int guiTick = Minecraft.getInstance().gui.hud.getGuiTicks();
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
}
