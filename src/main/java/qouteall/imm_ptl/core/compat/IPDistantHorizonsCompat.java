package qouteall.imm_ptl.core.compat;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiMcRenderingFadeMode;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingEngine;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.common.render.blaze.apply.BlazeDhMcCompositeRenderer;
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
import com.mojang.renderpearl.api.textures.GpuTexture;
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
import qouteall.imm_ptl.core.compat.distanthorizons_compatibility.IPDistantHorizonsVulkanBackup;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.IPVulkanStencil;
import qouteall.imm_ptl.core.render.StencilTargetHelper;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.Helper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;

/**
 * Keeps the Distant Horizons fade input intact while portal views render.
 * Core rendering code reaches Distant Horizons only through this class,
 * so it stays safe to load when Distant Horizons is absent.
 * <p>
 * The Distant Horizons API is used wherever it exposes the needed data.
 * The quad tree, the {@code vanillaFadeMode} config entry and the active OpenGL framebuffer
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
        // The frame whose fade input the backup holds.
        int frameIndex = -1;
        boolean hasFadeInput;
        boolean usesBlaze;
        boolean usesVulkan;
        @Nullable IPDistantHorizonsVulkanBackup vulkan;
        @Nullable IPDistantHorizonsBlazeBackup blaze;
        @Nullable IPDistantHorizonsGlBackup gl;
        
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
    
    private static boolean compositeFailed = false;
    private static boolean loggedFirstComposite = false;
    
    /**
     * Must be called while no render pass is open, right before the portal views of a view render.
     * Since Minecraft 26.4 the Blaze3D backend of Distant Horizons draws a view's LODs into Minecraft's main pass.
     * That draw only happens after the portal views, which is too late.
     * Each portal view re-renders the shared Distant Horizons textures and replaces the uniforms and the pending flag.
     * The outer view would then composite nothing, or the LODs of a portal view.
     * Compositing here draws the LODs while the textures still belong to this view.
     * A portal view draws over its own screen area afterwards.
     * The composite does nothing when Distant Horizons has not rendered a frame for this view.
     */
    public static void compositeLodsBeforePortalViews() {
        if (!isDHPresent || compositeFailed || IrisInterface.invoker.isShaders()) {
            return;
        }
        
        if (getRenderingEngine() != EDhApiRenderingEngine.BLAZE_3D) {
            return;
        }
        
        try {
            BlazeDhMcCompositeRenderer.INSTANCE.tryRenderWithOwnRenderPass();
            
            if (!loggedFirstComposite) {
                loggedFirstComposite = true;
                Helper.LOGGER.info("Distant Horizons LODs are now composited before the portal views");
            }
        }
        catch (Throwable e) {
            compositeFailed = true;
            Helper.LOGGER.error("Compositing Distant Horizons LODs before the portal views failed and is disabled", e);
        }
    }
    
    /**
     * Returns true when the fade can be limited to the portal view that is rendering.
     */
    public static boolean canFadeInPortalView() {
        if (failed) {
            return false;
        }
        
        if (IPBackend.isVulkan()) {
            return getVulkanStencilDepth() != null;
        }
        
        return GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    }
    
    /**
     * Returns Minecraft's depth texture when the portal stencil is active and the texture has stencil bits.
     * Returns null on the OpenGL backend.
     * A Vulkan render pass only tests the stencil when its depth attachment has a stencil aspect.
     * The compare mask is zero while no portal view limits the drawing.
     */
    @Nullable
    public static GpuTexture getVulkanStencilDepth() {
        if (!IPBackend.isVulkan() || IPVulkanStencil.getCompareMask() == 0) {
            return null;
        }
        
        GpuTexture depthTexture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture();
        if (depthTexture == null || !depthTexture.getFormat().hasStencilAspect()) {
            return null;
        }
        return depthTexture;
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
        
        EDhApiRenderingEngine engine = getRenderingEngine();
        if (engine != EDhApiRenderingEngine.BLAZE_3D && engine != EDhApiRenderingEngine.OPEN_GL) {
            // Distant Horizons has not bound a renderer yet, or an API override draws the LODs.
            return;
        }
        boolean useBlaze = engine == EDhApiRenderingEngine.BLAZE_3D;
        
        var mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int width = mainTarget.width;
        int height = mainTarget.height;
        
        boolean useVulkan = IPBackend.isVulkan();
        if (useVulkan) {
            if (backup.vulkan == null) {
                backup.vulkan = new IPDistantHorizonsVulkanBackup();
            }
            runPreservingGlState(backup.vulkan::save);
            if (!backup.vulkan.hasContent) {
                return;
            }
        }
        else if (useBlaze) {
            if (backup.blaze == null) {
                backup.blaze = new IPDistantHorizonsBlazeBackup();
            }
            runPreservingGlState(backup.blaze::save);
            if (!backup.blaze.hasContent) {
                return;
            }
        }
        else {
            if (backup.gl == null) {
                backup.gl = new IPDistantHorizonsGlBackup();
            }
            IPDistantHorizonsGlBackup gl = backup.gl;
            runPreservingGlState(() -> gl.save(width, height));
            if (!gl.hasContent) {
                return;
            }
        }
        
        if (!failed) {
            backup.hasFadeInput = true;
            backup.usesBlaze = useBlaze;
            backup.usesVulkan = useVulkan;
            backup.frameIndex = RenderStates.frameIndex;
            
            if (!loggedFirstUse) {
                loggedFirstUse = true;
                Helper.LOGGER.info(
                    "Distant Horizons fade input backup is active ({}x{}, {} backend)",
                    width, height, useVulkan ? "Vulkan" : useBlaze ? "Blaze3D" : "OpenGL"
                );
            }
        }
    }
    
    /**
     * Returns the rendering engine Distant Horizons draws with.
     * Returns null when no renderer has been bound yet.
     */
    @Nullable
    private static EDhApiRenderingEngine getRenderingEngine() {
        IDhApiRenderProxy renderProxy = DhApi.Delayed.renderProxy;
        if (renderProxy == null) {
            return null;
        }
        
        try {
            return renderProxy.getRenderingEngine();
        }
        catch (IllegalStateException e) {
            return null;
        }
    }
    
    private static void restoreFadeInput(ViewBackup backup) {
        if (!backup.hasFadeInput) {
            return;
        }
        
        if (backup.usesVulkan) {
            runPreservingGlState(backup.vulkan::restore);
        }
        else if (backup.usesBlaze) {
            runPreservingGlState(backup.blaze::restore);
        }
        else {
            runPreservingGlState(backup.gl::restore);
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
        
        if (IPBackend.isVulkan()) {
            return;
        }
        
        // A shader pack makes Distant Horizons draw through its own framebuffer override.
        if (IrisInterface.invoker.isShaders()) {
            return;
        }
        
        copyStencilAttached = attachPortalStencil(GlDhMetaRenderer.INSTANCE.getActiveFramebufferId());
    }
    
    private static boolean fadeStencilAttached = false;
    
    /**
     * Must be called right before the OpenGL backend draws the vanilla fade.
     * The fade framebuffer has no stencil bits, so a portal view's fade would cover the whole screen.
     * The fade shader samples the attached depth texture,
     * which works because it neither tests nor writes depth or stencil.
     */
    public static void beforeVanillaFade() {
        if (IPBackend.isVulkan()) {
            return;
        }
        
        fadeStencilAttached = attachPortalStencil(GlDhVanillaFadeShader.INSTANCE.frameBuffer);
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
    
    /**
     * Attaches Minecraft's depth-stencil texture to the framebuffer while the stencil test is active.
     * Returns true when it was attached.
     */
    private static boolean attachPortalStencil(int framebuffer) {
        if (copyStencilFailed || IPBackend.isVulkan() || framebuffer <= 0 || !GL11.glIsEnabled(GL11.GL_STENCIL_TEST)) {
            return false;
        }
        
        if (!(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture() instanceof GlTexture depthTexture)) {
            return false;
        }
        int depthTextureId = depthTexture.glId();
        if (!StencilTargetHelper.isDepthStencilTexture(depthTextureId)) {
            return false;
        }
        
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTextureId, 0
            );
            
            if (!loggedFirstCopyStencil) {
                loggedFirstCopyStencil = true;
                Helper.LOGGER.info("Distant Horizons drawing now respects the portal stencil");
            }
            return true;
        }
        catch (Throwable e) {
            copyStencilFailed = true;
            Helper.LOGGER.error("Attaching the portal stencil to Distant Horizons failed and is disabled", e);
            return false;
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
        int dhDepthTextureId = getDhDepthTextureGlId();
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
    
    /**
     * Returns the OpenGL name of the depth texture Distant Horizons draws into.
     * Returns -1 when it does not exist yet.
     */
    private static int getDhDepthTextureGlId() {
        IDhApiRenderProxy renderProxy = DhApi.Delayed.renderProxy;
        if (renderProxy == null) {
            return -1;
        }
        
        DhApiResult<Integer> result = renderProxy.getDhDepthTextureGlId();
        return result.success && result.payload != null ? result.payload : -1;
    }
    
    private static void runPreservingGlState(Runnable action) {
        if (IPBackend.isVulkan()) {
            // Raw OpenGL calls are invalid on the Vulkan backend.
            try {
                action.run();
            }
            catch (Throwable e) {
                failed = true;
                Helper.LOGGER.error("Distant Horizons fade input backup failed and is disabled", e);
            }
            return;
        }
        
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
