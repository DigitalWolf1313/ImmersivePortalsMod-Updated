package qouteall.imm_ptl.core;

import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.collision.ClientCollisionHelper;
import qouteall.q_misc_util.platform.event.ClientCommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import qouteall.imm_ptl.core.commands.ClientDebugCommand;
import qouteall.imm_ptl.core.compat.IPFlywheelCompat;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.miscellaneous.DubiousThings;
import qouteall.imm_ptl.core.miscellaneous.GcMonitor;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.network.ImmPtlNetworking;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.imm_ptl.core.portal.PortalRenderInfo;
import qouteall.imm_ptl.core.portal.animation.ClientPortalAnimationManagement;
import qouteall.imm_ptl.core.portal.animation.StableClientTimer;
import qouteall.imm_ptl.core.portal_memory.ClientPortalMemory;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.ForceMainThreadRebuild;
import qouteall.imm_ptl.core.render.GuiPortalRendering;
import qouteall.imm_ptl.core.render.ImmPtlViewArea;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.ShaderCodeTransformation;
import qouteall.imm_ptl.core.render.VisibleSectionDiscovery;
import qouteall.imm_ptl.core.render.context_management.CloudContext;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.optimization.GLResourceCache;
import qouteall.imm_ptl.core.render.optimization.SharedBlockMeshBuffers;
import qouteall.imm_ptl.core.render.renderer.RendererUsingFrameBuffer;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.render.renderer.RendererUsingStencil;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.imm_ptl.core.wiki.WikiClient;
import qouteall.q_misc_util.dimension.DimensionIntId;
import qouteall.q_misc_util.my_util.MyTaskList;

public class IPModMainClient {
    
    private static void showNvidiaVideoCardWarning() {
        IPGlobal.CLIENT_TASK_LIST.addTask(MyTaskList.withDelayCondition(
            () -> Minecraft.getInstance().level == null,
            MyTaskList.oneShotTask(() -> {
                if (IPMcHelper.isNvidiaVideocard()) {
                    if (!SodiumInterface.invoker.isSodiumPresent()) {
                        CHelper.printChat(
                            Component.translatable("imm_ptl.nvidia_warning")
                                .withStyle(ChatFormatting.RED)
                                .append(McHelper.getLinkText("https://github.com/CaffeineMC/sodium-fabric/issues/1486"))
                        );
                    }
                }
            })
        ));
    }
    
    private static void showQuiltWarning() {
        IPGlobal.CLIENT_TASK_LIST.addTask(MyTaskList.withDelayCondition(
            () -> Minecraft.getInstance().level == null,
            MyTaskList.oneShotTask(() -> {
                if (O_O.isQuilt()) {
                    if (IPConfig.getConfig().shouldDisplayWarning("quilt")) {
                        CHelper.printChat(
                            Component.translatable("imm_ptl.quilt_warning")
                                .append(IPMcHelper.getDisableWarningText("quilt"))
                        );
                    }
                }
            })
        ));
    }
    
    // Immersive Portals' chunk tracking does not send the view center.
    private static void updateChunkViewCenter() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            ClientChunkCache chunkSource = ((ClientLevel) player.level()).getChunkSource();
            chunkSource.updateViewCenter(player.chunkPosition().x(), player.chunkPosition().z());
        }
    }
    
    private static boolean deferredInitDone = false;
    
    /**
     * Initializes the parts that need the Minecraft instance.
     * Calling it more than once has no effect.
     */
    public static void runDeferredInit() {
        if (deferredInitDone) {
            return;
        }
        deferredInitDone = true;
        
        ShaderCodeTransformation.init();
        
        MyRenderHelper.init();
        
        IPCGlobal.rendererUsingStencil = new RendererUsingStencil();
        IPCGlobal.rendererUsingFrameBuffer = new RendererUsingFrameBuffer();
        
        IPCGlobal.renderer = IPBackend.isVulkan() ?
            IPCGlobal.rendererUsingFrameBuffer : IPCGlobal.rendererUsingStencil;
    }
    
    public static void init() {
        PortalRenderer.refreshClient();
        
        ClientWorldLoader.init();
        FogRendererContext.init();
        
        ClientTeleportationManager.init();
        
        IPGlobal.POST_CLIENT_TICK_EVENT.register(IPModMainClient::updateChunkViewCenter);
        
        // The Minecraft instance does not exist yet when NeoForge calls this during registration.
        // NeoForge runs the deferred part itself from the client setup event.
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.execute(IPModMainClient::runDeferredInit);
        }
        
        DubiousThings.init();
        
        CrossPortalEntityRenderer.init();
        
        GLResourceCache.init();
        
        ClientCollisionHelper.init();
        
        PortalRenderInfo.init();
        
        CloudContext.init();
        
        SharedBlockMeshBuffers.init();
        
        GcMonitor.initClient();
        
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            ClientDebugCommand.register(dispatcher);
        });
        
//        showIntelVideoCardWarning();
        
        showNvidiaVideoCardWarning();
        
        showQuiltWarning();
        
        StableClientTimer.init();
        
        ClientPortalAnimationManagement.init();
        
        WikiClient.init();
        
        VisibleSectionDiscovery.init();
        
        ImmPtlViewArea.init();
        
        IPFlywheelCompat.init();
    
        GuiPortalRendering._init();
        
        ImmPtlNetworking.initClient();
        ImmPtlNetworkConfig.initClient();
        
        ForceMainThreadRebuild.init();
        
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            IPGlobal.CLIENT_TASK_LIST.forceClearTasks();
        });
        
        DimensionIntId.initClient();
        
        ClientPortalMemory.init();
    }
    
}
