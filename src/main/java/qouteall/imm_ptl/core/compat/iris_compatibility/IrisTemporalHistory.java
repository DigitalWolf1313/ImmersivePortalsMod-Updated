package qouteall.imm_ptl.core.compat.iris_compatibility;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.targets.RenderTarget;
import net.irisshaders.iris.targets.RenderTargets;
import net.irisshaders.iris.uniforms.CameraUniforms;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the retained colortex contents of every view rendered through one Iris pipeline.
 * Only the main texture of each target is kept.
 * Iris copies the final data of flipped targets back to main at the end of the frame,
 * and the alt texture is always written before it is read.
 */
public final class IrisTemporalHistory {
    private record ViewKey(ResourceKey<Level> dimension, List<UUID> path) {}

    /** The saved main texture of one Iris render target. */
    private record Backup(GpuTexture texture, int width, int height, InternalTextureFormat format) {
        void destroy() {
            texture.close();
        }
    }

    private static final class View {
        final IrisTemporalViewState camera = new IrisTemporalViewState();
        final Map<Integer, Backup> textures = new HashMap<>();
        int lastFrame;
        boolean valid;

        void destroy() {
            textures.values().forEach(Backup::destroy);
            textures.clear();
            valid = false;
        }
    }

    private final Map<ViewKey, View> views = new HashMap<>();
    private View active;

    public void begin() {
        int frame = RenderStates.frameIndex;
        // A view absent for a full frame has no consecutive history. Release its VRAM promptly.
        views.values().removeIf(view -> {
            if (frame - view.lastFrame > 1) {
                view.destroy();
                return true;
            }
            return false;
        });
        Minecraft client = Minecraft.getInstance();
        ViewKey key = new ViewKey(client.level.dimension(),
            Collections.unmodifiableList(new ArrayList<>(WorldRenderInfo.getRenderingDescription())));
        active = views.computeIfAbsent(key, ignored -> new View());
        var target = client.gameRenderer.mainRenderTarget();
        var captured = CapturedRenderingState.INSTANCE;
        boolean continuous = active.camera.begin(frame, CameraUniforms.getUnshiftedCameraPosition(),
            captured.getGbufferModelView(), captured.getGbufferProjection(),
            target.width, target.height, ClientTeleportationManager.isTeleportingFrame);
        active.valid &= continuous;
        active.lastFrame = frame;
        IrisTemporalContext.activate(active.camera);
    }

    /**
     * Restores the saved textures after Iris resizes its targets and before its clear passes.
     * Returns true when the history was restored.
     * Returns false when the history was discarded.
     */
    public boolean restore(RenderTargets targets, boolean fullClear) {
        if (fullClear || !active.valid || !matches(targets)) {
            active.destroy();
            return false;
        }
        copy(targets, false);
        return true;
    }

    /**
     * Saves the retained textures.
     * This must run after Iris's final pass, which copies flipped targets back to main.
     */
    public void save(RenderTargets targets, PackDirectives directives) {
        var cleared = directives.getRenderTargetDirectives().getBuffersToBeCleared();
        for (int i = 0; i < targets.getRenderTargetCount(); i++) {
            RenderTarget source = targets.get(i);
            if (source == null || cleared.contains(i)) continue;
            Backup backup = active.textures.get(i);
            if (backup != null && !fits(source, backup)) {
                backup.destroy();
                backup = null;
            }
            if (backup == null) {
                active.textures.put(i, createBackup(i, source));
            }
        }
        copy(targets, true);
        active.valid = true;
    }

    private static GpuTexture mainTexture(RenderTarget target) {
        return target.getTextureView(false, false).texture();
    }

    private static Backup createBackup(int index, RenderTarget source) {
        GpuTexture live = mainTexture(source);
        int usage = GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
        GpuTexture texture = RenderSystem.getDevice().createTexture(
            "ip_history_" + index, usage, live.getFormat(), source.getWidth(), source.getHeight(), 1, 1);
        return new Backup(texture, source.getWidth(), source.getHeight(), source.getInternalFormat());
    }

    private boolean matches(RenderTargets targets) {
        for (var entry : active.textures.entrySet()) {
            RenderTarget target = targets.get(entry.getKey());
            if (target == null || !fits(target, entry.getValue())) return false;
        }
        return true;
    }

    private static boolean fits(RenderTarget target, Backup backup) {
        return target.getWidth() == backup.width() && target.getHeight() == backup.height()
            && target.getInternalFormat() == backup.format();
    }

    private void copy(RenderTargets targets, boolean saving) {
        if (active.textures.isEmpty()) return;
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        for (var entry : active.textures.entrySet()) {
            GpuTexture live = mainTexture(targets.get(entry.getKey()));
            Backup backup = entry.getValue();
            GpuTexture from = saving ? live : backup.texture();
            GpuTexture to = saving ? backup.texture() : live;
            encoder.copyTextureToTexture(from, to, 0, 0, 0, 0, 0, backup.width(), backup.height());
        }
    }

    public void destroy() {
        for (View view : views.values()) {
            if (IrisTemporalContext.current() == view.camera) IrisTemporalContext.activate(null);
            view.destroy();
        }
        views.clear();
        active = null;
    }
}
