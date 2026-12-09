package qouteall.imm_ptl.core.mixin.client;

import net.minecraft.client.gui.components.debug.DebugEntryFps;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

import java.util.List;
import net.minecraft.client.gui.components.debug.DebugGroup;

/**
 * The debug screen is built from entries now. The FPS entry is in every default profile, so it carries the portal text.
 */
@Mixin(DebugEntryFps.class)
public class MixinDebugScreenOverlay {
    private static final DebugGroup IP_DEBUG_GROUP = DebugGroup.Builder.titled("Immersive Portals").build();
    
    @Inject(method = "display", at = @At("TAIL"))
    private void onDisplay(
        DebugScreenDisplayer displayer, @Nullable Level level,
        @Nullable LevelChunk clientChunk, @Nullable LevelChunk serverChunk, CallbackInfo ci
    ) {
        List<String> debugText = RenderStates.collectDebugText();
        
        for (String line : debugText) {
            if (IPGlobal.moveDebugTextToTop) {
                displayer.addPriorityLine(line);
            }
            else {
                displayer.addToGroup(IP_DEBUG_GROUP, line);
            }
        }
    }
}
