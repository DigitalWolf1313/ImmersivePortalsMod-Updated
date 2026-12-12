package qouteall.imm_ptl.core.compat;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiMcRenderingFadeMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;
import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader;
import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.level.ClientLevelModule;
import com.seibel.distanthorizons.core.level.DhClientLevel;
import com.seibel.distanthorizons.core.level.DhClientServerLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.Helper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the Distant Horizons fade input intact while portal views render.
 * Core rendering code reaches Distant Horizons only through this class,
 * so it stays safe to load when Distant Horizons is absent.
 * <p>
 * The active meta framebuffer, the render state and {@code vanillaFadeMode}
 * are read from Distant Horizons internals, because the API does not expose them.
 */
public class IPDistantHorizonsCompat {
    
    public static boolean isDHPresent = false;
    
    public static void init() {
        if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
            Helper.LOGGER.info("Distant Horizons is present");
            isDHPresent = true;
        }
    }
    
    private static final long TICK_INTERVAL_NANOS = 50_000_000L;
    private static final long OWNER_TAKEOVER_NANOS = 500_000_000L;
    private static final Map<ResourceKey<Level>, LevelState> levelStates = new HashMap<>();
    private static boolean quadTreeTickingFailed = false;
    private static boolean loggedFirstQuadTreeTick = false;
    
    private static class LevelState {
        @Nullable List<UUID> owner;
        long ownerLastSeenNanos;
        long lastTickNanos;
    }
    
    /**
     * What a portal view overwrites and its parent view reads again.
     */
    private static class ViewBackup {
        int framebuffer = -1;
        int colorRenderbuffer = -1;
        int depthRenderbuffer = -1;
        int width = 0;
        int height = 0;
        
        // The frame whose fade input the backup holds.
        int frameIndex = -1;
        boolean hasFadeInput;
        
        @Nullable DhMat4f mcModelViewMatrix;
        @Nullable DhMat4f mcProjectionMatrix;
        @Nullable IClientLevelWrapper levelWrapper;
        float partialTickTime;
    }
    
    // Indexed by the number of portal views around the parent view.
    private static final List<ViewBackup> viewBackups = new ArrayList<>();
    private static int portalViewDepth = 0;
    
    private static boolean failed = false;
    private static boolean loggedFirstUse = false;
    
    /**
     * Must be called on the render thread while a portal view renders,
     * before Distant Horizons renders that view.
     * Does nothing when the rendered level is the player's own level.
     */
    public static void tickRenderedLevel() {
        if (quadTreeTickingFailed || !WorldRenderInfo.isRendering()) {
            return;
        }
        
        Minecraft client = Minecraft.getInstance();
        ClientLevel renderedLevel = client.level;
        if (client.player == null || renderedLevel == null || renderedLevel == client.player.level()) {
            return;
        }
        
        try {
            tickLevel(renderedLevel);
        }
        catch (Throwable e) {
            quadTreeTickingFailed = true;
            Helper.LOGGER.error("Distant Horizons portal quad tree ticking failed and is disabled", e);
        }
    }
    
    private static void tickLevel(ClientLevel level) {
        ClientLevelModule clientside = getClientLevelModule(level);
        if (clientside == null) {
            return;
        }
        
        ClientLevelModule.ClientRenderState renderState = clientside.ClientRenderStateRef.get();
        if (renderState == null) {
            return;
        }
        
        long now = System.nanoTime();
        LevelState state = levelStates.computeIfAbsent(level.dimension(), k -> new LevelState());
        
        List<UUID> view = WorldRenderInfo.getRenderingDescription();
        if (!view.equals(state.owner)) {
            if (state.owner != null && now - state.ownerLastSeenNanos < OWNER_TAKEOVER_NANOS) {
                return;
            }
            
            Helper.LOGGER.info(
                "Distant Horizons quad tree of {} is now driven by portal view {}",
                level.dimension().location(), view
            );
            state.owner = view;
            
            // System.nanoTime has an arbitrary origin, so the first tick cannot compare against zero.
            state.lastTickNanos = now - TICK_INTERVAL_NANOS;
        }
        state.ownerLastSeenNanos = now;
        
        if (now - state.lastTickNanos < TICK_INTERVAL_NANOS) {
            return;
        }
        state.lastTickNanos = now;
        
        Vec3 cameraPos = WorldRenderInfo.getCameraPos();
        int blockX = Mth.floor(cameraPos.x);
        int blockZ = Mth.floor(cameraPos.z);
        
        if (!loggedFirstQuadTreeTick) {
            loggedFirstQuadTreeTick = true;
            Helper.LOGGER.debug(
                "Ticking Distant Horizons quad tree of {} at ({}, {})",
                level.dimension().location(), blockX, blockZ
            );
        }
        renderState.quadtree.tryTick(new DhBlockPos2D(blockX, blockZ));
    }
    
    @Nullable
    private static ClientLevelModule getClientLevelModule(ClientLevel level) {
        IClientLevelWrapper wrapper = ClientLevelWrapper.getWrapper(level);
        if (wrapper == null) {
            return null;
        }
        
        IDhLevel dhLevel = wrapper.getDhLevel();
        if (dhLevel instanceof DhClientLevel clientLevel) {
            return clientLevel.clientside;
        }
        if (dhLevel instanceof DhClientServerLevel clientServerLevel) {
            return clientServerLevel.clientside;
        }
        return null;
    }
    
    /**
     * Backs up what the parent view needs before a portal view renders.
     */
    public static void beforePortalView() {
        if (!isDHPresent) {
            return;
        }
        
        if (viewBackups.size() <= portalViewDepth) {
            viewBackups.add(new ViewBackup());
        }
        ViewBackup backup = viewBackups.get(portalViewDepth);
        
        // Distant Horizons only sets these at the start of a view, and fades again after its portals.
        backup.mcModelViewMatrix = ClientApi.RENDER_STATE.mcModelViewMatrix;
        backup.mcProjectionMatrix = ClientApi.RENDER_STATE.mcProjectionMatrix;
        backup.levelWrapper = ClientApi.RENDER_STATE.clientLevelWrapper;
        backup.partialTickTime = ClientApi.RENDER_STATE.partialTickTime;
        
        saveFadeInput(backup, portalViewDepth == 0);
        portalViewDepth++;
    }
    
    /**
     * Restores what {@link #beforePortalView} backed up.
     */
    public static void afterPortalView() {
        if (!isDHPresent) {
            return;
        }
        
        portalViewDepth--;
        ViewBackup backup = viewBackups.get(portalViewDepth);
        
        ClientApi.RENDER_STATE.mcModelViewMatrix = backup.mcModelViewMatrix;
        ClientApi.RENDER_STATE.mcProjectionMatrix = backup.mcProjectionMatrix;
        ClientApi.RENDER_STATE.clientLevelWrapper = backup.levelWrapper;
        ClientApi.RENDER_STATE.partialTickTime = backup.partialTickTime;
        
        restoreFadeInput(backup);
    }
    
    /**
     * Returns true when the fade can be limited to the portal view that is rendering.
     */
    public static boolean canFadeInPortalView() {
        return !failed && GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    }
    
    private static void saveFadeInput(ViewBackup backup, boolean isOuterWorld) {
        backup.hasFadeInput = false;
        
        if (failed || !isFadeInputNeeded()) {
            return;
        }
        
        // The outer world's fade input is the same for all of its portal views in a frame,
        // while deeper views differ from each other.
        if (isOuterWorld && backup.frameIndex == RenderStates.frameIndex) {
            backup.hasFadeInput = true;
            return;
        }
        
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        if (dhFramebuffer <= 0) {
            return;
        }
        
        var mainTarget = Minecraft.getInstance().getMainRenderTarget();
        int width = mainTarget.viewWidth;
        int height = mainTarget.viewHeight;
        
        runPreservingGlState(() -> {
            ensureBackupBuffers(backup, width, height);
            blit(dhFramebuffer, backup.framebuffer, width, height);
        });
        
        if (!failed) {
            backup.hasFadeInput = true;
            backup.frameIndex = RenderStates.frameIndex;
            
            if (!loggedFirstUse) {
                loggedFirstUse = true;
                Helper.LOGGER.info("Distant Horizons fade input backup is active ({}x{})", width, height);
            }
        }
    }
    
    private static void restoreFadeInput(ViewBackup backup) {
        if (!backup.hasFadeInput) {
            return;
        }
        
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        if (dhFramebuffer <= 0) {
            return;
        }
        
        runPreservingGlState(() -> blit(backup.framebuffer, dhFramebuffer, backup.width, backup.height));
    }
    
    private static boolean fadeStencilAttached = false;
    private static boolean fadeStencilFailed = false;
    private static boolean loggedFirstFadeStencil = false;
    
    /**
     * Must be called right before the OpenGL backend draws the vanilla fade.
     * The fade framebuffer has no stencil bits, so a portal view's fade would cover the whole screen.
     * The fade shader samples the attached depth texture,
     * which works because it neither tests nor writes depth or stencil.
     */
    public static void beforeVanillaFade() {
        fadeStencilAttached = false;
        
        int fadeFramebuffer = GlDhVanillaFadeShader.INSTANCE.frameBuffer;
        if (fadeStencilFailed || fadeFramebuffer <= 0 || !GL11.glIsEnabled(GL11.GL_STENCIL_TEST)) {
            return;
        }
        
        var mainTarget = Minecraft.getInstance().getMainRenderTarget();
        int depthTextureId = mainTarget.getDepthTextureId();
        if (depthTextureId <= 0 || !isDepthStencilTexture(depthTextureId)) {
            return;
        }
        
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fadeFramebuffer);
            GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D,
                mainTarget.getDepthTextureId(), 0
            );
            fadeStencilAttached = true;
            
            if (!loggedFirstFadeStencil) {
                loggedFirstFadeStencil = true;
                Helper.LOGGER.info("Distant Horizons fade now respects the portal stencil");
            }
        }
        catch (Throwable e) {
            fadeStencilFailed = true;
            Helper.LOGGER.error("Attaching the portal stencil to the Distant Horizons fade failed and is disabled", e);
        }
        finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        }
    }
    
    /**
     * Returns true when the texture has stencil bits.
     */
    private static boolean isDepthStencilTexture(int textureId) {
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
            int format = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            return format == GL30.GL_DEPTH24_STENCIL8 || format == GL30.GL_DEPTH32F_STENCIL8;
        }
        finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
        }
    }
    
    /**
     * Must be called right after the OpenGL backend has drawn the vanilla fade.
     */
    public static void afterVanillaFade() {
        if (!fadeStencilAttached) {
            return;
        }
        fadeStencilAttached = false;
        
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, GlDhVanillaFadeShader.INSTANCE.frameBuffer);
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0
        );
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
    }
    
    private static boolean isFadeInputNeeded() {
        IDhApiConfig configs = DhApi.Delayed.configs;
        if (configs == null) {
            // Distant Horizons has not finished initializing, so it is not rendering LODs.
            return false;
        }
        
        if (!configs.graphics().renderingEnabled().getValue()) {
            return false;
        }
        
        boolean fadeEnabled =
            Config.Client.Advanced.Graphics.Quality.vanillaFadeMode.get() != EDhApiMcRenderingFadeMode.NONE
                || configs.debugging().lodOnlyMode().getValue();
        if (!fadeEnabled) {
            return false;
        }
        
        // Fading is not used while a shader pack is active.
        return !IrisInterface.invoker.isShaders();
    }
    
    private static void ensureBackupBuffers(ViewBackup backup, int width, int height) {
        if (backup.framebuffer == -1) {
            backup.framebuffer = GL30.glGenFramebuffers();
            backup.colorRenderbuffer = GL30.glGenRenderbuffers();
            backup.depthRenderbuffer = GL30.glGenRenderbuffers();
            backup.width = 0;
            backup.height = 0;
        }
        
        if (backup.width == width && backup.height == height) {
            return;
        }
        
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, backup.colorRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL11.GL_RGBA8, width, height);
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, backup.depthRenderbuffer);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT32F, width, height);
        
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, backup.framebuffer);
        GL30.glFramebufferRenderbuffer(
            GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_RENDERBUFFER, backup.colorRenderbuffer
        );
        GL30.glFramebufferRenderbuffer(
            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, backup.depthRenderbuffer
        );
        
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Backup framebuffer is incomplete: " + status);
        }
        
        backup.width = width;
        backup.height = height;
        
        // The old contents are gone after reallocating the storage.
        backup.frameIndex = -1;
    }
    
    private static void blit(int readFramebuffer, int drawFramebuffer, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        
        GL30.glBlitFramebuffer(
            0, 0, width, height,
            0, 0, width, height,
            GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT,
            GL11.GL_NEAREST
        );
    }
    
    private static void runPreservingGlState(Runnable action) {
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRenderbuffer = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
        boolean scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        
        try {
            action.run();
        }
        catch (Throwable e) {
            failed = true;
            Helper.LOGGER.error("Distant Horizons fade input backup failed and is disabled", e);
        }
        finally {
            if (scissorWasEnabled) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, previousRenderbuffer);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        }
    }
}
