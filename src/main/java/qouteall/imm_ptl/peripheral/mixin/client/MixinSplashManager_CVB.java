package qouteall.imm_ptl.peripheral.mixin.client;

import net.minecraft.client.resources.SplashManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(SplashManager.class)
public class MixinSplashManager_CVB {
    // The list is immutable, so it is replaced with an edited copy.
    @Shadow
    private List<Component> splashes;
    
    @Inject(method = "apply(Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void onApply(
        List<Component> list, ResourceManager resourceManager, ProfilerFiller profiler, CallbackInfo ci
    ) {
        List<Component> edited = new ArrayList<>(splashes.size() + 2);
        for (Component splash : splashes) {
            String text = splash.getString();
            if (text.equals("Euclidian!")) {
                edited.add(Component.literal("Non-Euclidian!").setStyle(splash.getStyle()));
            }
            else if (text.equals("Slow acting portals!")) {
                edited.add(Component.literal("Fast acting portals!").setStyle(splash.getStyle()));
                edited.add(Component.literal("Immersive Portals!").setStyle(splash.getStyle()));
            }
            else {
                edited.add(splash);
            }
        }
        splashes = List.copyOf(edited);
    }
}
