package qouteall.imm_ptl.core.compat;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiMcRenderingFadeMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;
import com.seibel.distanthorizons.common.render.blaze.BlazeDhRenderApiDefinition;
import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.level.ClientLevelModule;
import com.seibel.distanthorizons.core.level.DhClientLevel;
import com.seibel.distanthorizons.core.level.DhClientServerLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.AbstractDhRenderApiDefinition;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import com.mojang.renderpearl.backend.opengl.GlTexture;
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

import qouteall.imm_ptl.core.compat.distanthorizons_compatibility.IPDistantHorizonsBlazeBackup;
import qouteall.imm_ptl.core.compat.distanthorizons_compatibility.IPDistantHorizonsGlBackup;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.render.StencilTargetHelper;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.Helper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the Distant Horizons fade input intact while portal views render.
 * Core rendering code reaches Distant Horizons only through this class,
 * so it stays safe to load when Distant Horizons is absent.
 * <p>
 * The active meta framebuffer and {@code vanillaFadeMode} are read from Distant Horizons internals,
 * because the API does not expose them.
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
    
    // The frame whose fade input the backup holds.
    private static int backupFrameIndex = -1;
    private static boolean hasBackup = false;
    private static boolean backupUsesBlaze = false;
    // 0 means not known yet, 1 means Blaze3D backend, 2 means OpenGL backend.
    private static int blazeBackendState = 0;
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
                level.dimension().identifier(), view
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
                level.dimension().identifier(), blockX, blockZ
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
     * Backs up the fade input before an outermost portal view renders.
     */
    public static void beforeOuterPortalView() {
        if (isDHPresent) {
            save();
        }
    }
    
    /**
     * Restores the fade input after an outermost portal view has rendered.
     */
    public static void afterOuterPortalView() {
        if (isDHPresent) {
            restore();
        }
    }
    
    private static void save() {
        hasBackup = false;
        
        if (failed || !isFadeInputNeeded()) {
            return;
        }
        
        // Every restore writes the same contents back,
        // so a backup taken for one portal view stays valid for the other views of the frame.
        if (backupFrameIndex == RenderStates.frameIndex) {
            hasBackup = true;
            return;
        }
        
        boolean useBlaze = isBlazeBackend();
        
        var mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int width = mainTarget.width;
        int height = mainTarget.height;
        
        if (useBlaze) {
            runPreservingGlState(IPDistantHorizonsBlazeBackup::save);
            if (!IPDistantHorizonsBlazeBackup.hasContent) {
                return;
            }
        }
        else {
            runPreservingGlState(() -> IPDistantHorizonsGlBackup.save(width, height));
            if (!IPDistantHorizonsGlBackup.hasContent) {
                return;
            }
        }
        
        if (!failed) {
            hasBackup = true;
            backupUsesBlaze = useBlaze;
            backupFrameIndex = RenderStates.frameIndex;
            
            if (!loggedFirstUse) {
                loggedFirstUse = true;
                Helper.LOGGER.info(
                    "Distant Horizons fade input backup is active ({}x{}, {} backend)",
                    width, height, useBlaze ? "Blaze3D" : "OpenGL"
                );
            }
        }
    }
    
    private static boolean isBlazeBackend() {
        if (blazeBackendState == 0) {
            AbstractDhRenderApiDefinition definition =
                SingletonInjector.INSTANCE.get(AbstractDhRenderApiDefinition.class);
            if (definition == null) {
                return false;
            }
            blazeBackendState = definition instanceof BlazeDhRenderApiDefinition ? 1 : 2;
        }
        return blazeBackendState == 1;
    }
    
    private static void restore() {
        if (!hasBackup) {
            return;
        }
        hasBackup = false;
        
        if (backupUsesBlaze) {
            runPreservingGlState(IPDistantHorizonsBlazeBackup::restore);
        }
        else {
            runPreservingGlState(IPDistantHorizonsGlBackup::restore);
        }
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
    
    private static boolean copyStencilAttached = false;
    private static boolean copyStencilFailed = false;
    private static boolean loggedFirstCopyStencil = false;
    
    /**
     * Must be called right before Distant Horizons copies its LODs into Minecraft's color texture.
     * The copy draws through Distant Horizons' own framebuffer, whose depth texture has no stencil bits.
     * Without a stencil attachment the stencil test passes everywhere,
     * so a portal view's LODs would cover the whole screen instead of only the portal area.
     * This attaches Minecraft's depth-stencil texture so the stencil state of the portal renderer takes effect.
     */
    public static void beforeLodCopy() {
        copyStencilAttached = false;
        
        if (copyStencilFailed || !GL11.glIsEnabled(GL11.GL_STENCIL_TEST)) {
            return;
        }
        
        // A shader pack makes Distant Horizons draw through its own framebuffer override.
        if (IrisInterface.invoker.isShaders()) {
            return;
        }
        
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        if (dhFramebuffer <= 0) {
            return;
        }
        
        if (!(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture() instanceof GlTexture depthTexture)) {
            return;
        }
        int depthTextureId = depthTexture.glId();
        if (!StencilTargetHelper.isDepthStencilTexture(depthTextureId)) {
            return;
        }
        
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, dhFramebuffer);
            GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTextureId, 0
            );
            copyStencilAttached = true;
            
            if (!loggedFirstCopyStencil) {
                loggedFirstCopyStencil = true;
                Helper.LOGGER.info("Distant Horizons LOD copy now respects the portal stencil");
            }
        }
        catch (Throwable e) {
            copyStencilFailed = true;
            Helper.LOGGER.error("Attaching the stencil to the Distant Horizons LOD copy failed and is disabled", e);
        }
        finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        }
    }
    
    /**
     * Must be called right after Distant Horizons has copied its LODs into Minecraft's color texture.
     * Gives Distant Horizons' framebuffer its own depth texture back.
     */
    public static void afterLodCopy() {
        if (!copyStencilAttached) {
            return;
        }
        copyStencilAttached = false;
        
        int dhFramebuffer = GlDhMetaRenderer.INSTANCE.getActiveFramebufferId();
        int dhDepthTextureId = GlDhMetaRenderer.INSTANCE.getActiveDepthTextureId();
        if (dhFramebuffer <= 0 || dhDepthTextureId <= 0) {
            return;
        }
        
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, dhFramebuffer);
            
            // Detaching the combined attachment clears both the depth and the stencil attachment.
            GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0
            );
            GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, dhDepthTextureId, 0
            );
        }
        catch (Throwable e) {
            copyStencilFailed = true;
            Helper.LOGGER.error("Restoring the Distant Horizons depth attachment failed", e);
        }
        finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        }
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
