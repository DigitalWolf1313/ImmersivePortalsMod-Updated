package qouteall.imm_ptl.core.compat.mixin.xaero;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Xaero's World Map blocks the render thread until the map thread finishes its current region load
 * whenever the player's level changes.
 * With big maps and rapid dimension switching, that wait becomes a lag spike.
 * This mixin postpones the level change to a later frame while a region load is in progress.
 * Xaero's map writer already ignores frames where the main level differs from the processor's level,
 * so postponing is safe.
 */
@Pseudo
@Mixin(targets = "xaero.map.MapProcessor", remap = false)
public abstract class MixinXaeroMapProcessor {
    /**
     * After this long the level change is no longer postponed, so it cannot starve.
     */
    @Unique
    private static final long ip$MAX_DEFER_NANOS = 250_000_000L;

    @Shadow
    public ClientLevel mainWorld;

    @Shadow
    private ClientLevel world;

    @Shadow
    private ClientLevel newWorld;

    @Shadow
    private boolean isLoading;

    @Shadow
    @Final
    private Object loadingSync;

    @Shadow
    public abstract void checkForWorldUpdate();

    @Unique
    private long ip$deferStartNanos = -1L;

    @Unique
    private boolean ip$deferredThisCall;

    @Inject(method = "checkForWorldUpdate", at = @At("HEAD"), cancellable = true)
    private void ip$deferWorldUpdate(CallbackInfo ci) {
        ClientLevel target = mainWorld;
        boolean levelSwitchPending = target != null && target != world && target != newWorld;
        if (!levelSwitchPending) {
            ip$deferStartNanos = -1L;
            return;
        }

        boolean loading;
        synchronized (loadingSync) {
            loading = isLoading;
        }

        long now = System.nanoTime();
        if (ip$deferStartNanos == -1L) {
            if (!loading) {
                return;
            }
            ip$deferStartNanos = now;
        }

        if (loading && now - ip$deferStartNanos <= ip$MAX_DEFER_NANOS) {
            ip$deferredThisCall = true;
            ci.cancel();
            return;
        }

        ip$deferStartNanos = -1L;
    }

    @Inject(method = "setMainValues", at = @At("HEAD"))
    private void ip$beginSetMainValues(CallbackInfo ci) {
        ip$deferredThisCall = false;
    }

    @Inject(method = "setMainValues", at = @At("TAIL"))
    private void ip$retryPostponedWorldUpdate(CallbackInfo ci) {
        if (ip$deferStartNanos != -1L && !ip$deferredThisCall) {
            checkForWorldUpdate();
        }
    }
}