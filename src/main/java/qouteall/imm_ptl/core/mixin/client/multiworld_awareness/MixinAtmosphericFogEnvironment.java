package qouteall.imm_ptl.core.mixin.client.multiworld_awareness;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

@Mixin(AtmosphericFogEnvironment.class)
public class MixinAtmosphericFogEnvironment {
    @Shadow
    private float rainFogMultiplier;
    
    // Vanilla keeps one smoothed rain fog value in this shared environment object.
    // Every view that is set up would otherwise pull it towards its own dimension's rain level.
    // A portal view into a rainy overworld then thickens the fog of the view that contains it.
    @Unique
    private Map<ResourceKey<Level>, Float> ip_rainFogMultipliers;
    
    // Mixin does not run field initializers for the target class, so the map is created on first use.
    @Unique
    private Map<ResourceKey<Level>, Float> ip_getRainFogMultipliers() {
        if (ip_rainFogMultipliers == null) {
            ip_rainFogMultipliers = new HashMap<>();
        }
        return ip_rainFogMultipliers;
    }
    
    @Inject(method = "setupFog", at = @At("HEAD"))
    private void ip_loadRainFogOfDimension(
        FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker,
        CallbackInfo ci
    ) {
        rainFogMultiplier = ip_getRainFogMultipliers().getOrDefault(level.dimension(), 0.0F);
    }
    
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void ip_storeRainFogOfDimension(
        FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker,
        CallbackInfo ci
    ) {
        ip_getRainFogMultipliers().put(level.dimension(), rainFogMultiplier);
    }
}
