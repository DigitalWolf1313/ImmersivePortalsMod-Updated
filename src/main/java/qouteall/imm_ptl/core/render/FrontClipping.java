package qouteall.imm_ptl.core.render;

import java.util.Arrays;
import java.util.Map;
import java.util.HashMap;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEShader;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.my_util.Plane;

public class FrontClipping {
    private static final Minecraft client = Minecraft.getInstance();
    private static double[] activeClipPlaneEquationBeforeModelView;
    private static double[] activeClipPlaneAfterModelView;
    
    public static boolean isClippingEnabled = false;
    
    // The secondary plane is an extra outer clipping plane that is used together with the primary plane.
    // Only entity shaders read it, so it is only enabled while entities are being rendered.
    private static double[] secondaryClipPlaneEquationBeforeModelView;
    
    public static boolean isSecondaryClippingEnabled = false;
    
    public static final double ADJUSTMENT = 0.01;
    
    public static void disableSecondaryClipping() {
        if (isSecondaryClippingEnabled) {
            if (!IPBackend.isVulkan()) {
                GL11.glDisable(GL11.GL_CLIP_PLANE1);
            }
            isSecondaryClippingEnabled = false;
        }
        secondaryClipPlaneEquationBeforeModelView = null;
    }
    
    /**
     * Clips the entity by the outer clipping plane of the portal in addition to the primary plane.
     * Does nothing when the primary plane is not enabled, because then the single-plane path is used instead.
     */
    public static void setupSecondaryOuterClipping(Portal portal) {
        if (!IPCGlobal.useFrontClipping || !IPGlobal.enableClippingMechanism || !isClippingEnabled) {
            return;
        }
        
        double[] equation = getClipEquationOuter(portal);
        if (equation == null) {
            disableSecondaryClipping();
            return;
        }
        
        secondaryClipPlaneEquationBeforeModelView = equation;
        
        if (!isSecondaryClippingEnabled) {
            if (!IPBackend.isVulkan()) {
                GL11.glEnable(GL11.GL_CLIP_PLANE1);
            }
            isSecondaryClippingEnabled = true;
        }
    }
    
    public static void disableClipping() {
        disableSecondaryClipping();
        if (IPGlobal.enableClippingMechanism) {
            if (isClippingEnabled) {
                if (!IPBackend.isVulkan()) {
                    GL11.glDisable(GL11.GL_CLIP_PLANE0);
                }
                isClippingEnabled = false;
            }
        }
    }
    
    private static void enableClipping() {
        if (IPGlobal.enableClippingMechanism) {
            if (!isClippingEnabled) {
                // Vulkan has no switch for clip distances, so the equation is bound as a uniform instead.
                if (!IPBackend.isVulkan()) {
                    GL11.glEnable(GL11.GL_CLIP_PLANE0);
                }
                isClippingEnabled = true;
            }
        }
    }
    
    public static void updateInnerClipping(PoseStack matrixStack) {
        Matrix4f modelView = matrixStack.last().pose();
        updateInnerClipping(modelView);
    }
    
    public static void updateInnerClipping(Matrix4f modelView) {
        if (PortalRendering.isRendering()) {
            setupInnerClipping(
                PortalRendering.getActiveClippingPlane(),
                modelView, 0
            );
        }
        else {
            disableClipping();
        }
    }
    
    // NOTE the actual clipping plane is related to current model view matrix
    public static void setupInnerClipping(
        Plane clipping, Matrix4f modelView, double adjustment
    ) {
        if (!IPCGlobal.useFrontClipping) {
            return;
        }
        
        // Note: the normal of plane points to the non-clipped side
        
        if (clipping != null) {
            activeClipPlaneEquationBeforeModelView =
                getClipEquationInner(clipping.pos(), clipping.normal(), adjustment);
            activeClipPlaneAfterModelView =
                transformClipEquation(activeClipPlaneEquationBeforeModelView, modelView);
            
            enableClipping();
        }
        else {
            activeClipPlaneEquationBeforeModelView = null;
            disableClipping();
        }
    }
    
    private static double[] transformClipEquation(
        double[] equation, Matrix4f modelView
    ) {
        Vector4f eq =
            new Vector4f((float) equation[0], (float) equation[1], (float) equation[2], (float) equation[3]);
        Matrix4f m = new Matrix4f(modelView);
        m.invert();
        m.transpose();
        m.transform(eq);
        return new double[]{eq.x(), eq.y(), eq.z(), eq.w()};
    }
    
    private static double[] getClipEquationInner(
        Vec3 clippingPoint, Vec3 clippingDirection, double correction
    ) {
        Vec3 cameraPos = CHelper.getCurrentCameraPos();
        
        Vec3 planeNormal = clippingDirection;
        
        Vec3 portalPos = clippingPoint
            .add(planeNormal.scale(correction))
            .subtract(cameraPos);
        
        //equation: planeNormal * p + c > 0
        //-planeNormal * portalCenter = c
        double c = planeNormal.scale(-1).dot(portalPos);
        
        return new double[]{
            planeNormal.x, planeNormal.y, planeNormal.z, c
        };
    }
    
    public static void setupOuterClipping(PoseStack matrixStack, Portal portal) {
        setupOuterClipping(matrixStack.last().pose(), portal);
    }
    
    public static void setupOuterClipping(Matrix4f modelView, Portal portal) {
        if (!IPCGlobal.useFrontClipping) {
            return;
        }
        
        double[] clipEquationOuter = getClipEquationOuter(portal);
        
        if (clipEquationOuter != null) {
            activeClipPlaneEquationBeforeModelView = clipEquationOuter;
            activeClipPlaneAfterModelView = transformClipEquation(
                activeClipPlaneEquationBeforeModelView, modelView
            );
            enableClipping();
        }
        else {
            activeClipPlaneEquationBeforeModelView = null;
            disableClipping();
        }
    }
    
    // "double @Nullable []" is weird...
    private static double @Nullable [] getClipEquationOuter(Portal portal) {
        @Nullable Plane outerClipping = portal.getPortalShape()
            .getOuterClipping(portal.getThisSideState());
        
        if (outerClipping == null) {
            return null;
        }
        
        Vec3 planeNormal = outerClipping.normal();
        
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        
        Vec3 portalPos = outerClipping.pos()
            .subtract(cameraPos);
        
        //equation: planeNormal * p + c > 0
        //-planeNormal * portalCenter = c
        double c = planeNormal.scale(-1).dot(portalPos);
        
        return new double[]{
            planeNormal.x, planeNormal.y, planeNormal.z, c
        };
    }
    
    public static double[] getActiveClipPlaneEquationBeforeModelView() {
        return activeClipPlaneEquationBeforeModelView;
    }
    
    public static double[] getActiveClipPlaneEquationAfterModelView() {
        return activeClipPlaneAfterModelView;
    }
    
    /**
     * Makes every draw apply the active clipping plane, whatever it draws.
     * Draws of the portal view area and fog set this.
     */
    public static boolean forceApplyClipping = false;
    
    /**
     * Set while terrain layers are drawn.
     */
    public static boolean isRenderingTerrain = false;
    
    /**
     * Set while the translucent particles are drawn.
     */
    public static boolean isRenderingParticles = false;
    
    /**
     * The name of the uniform block that holds the clipping equation in the transformed shaders.
     */
    public static final String CLIPPING_BLOCK_NAME = "IPClipping";
    
    private static int clippingBuffer = 0;
    private static final float[] uploadedEquation = new float[]{Float.NaN, 0, 0, 0, 0, 0, 0, 0};
    private static final float[] equationScratch = new float[8];
    
    /**
     * Called by the command encoder mixin after a program is set up for a draw.
     * Only some kinds of draws are clipped, as the plane equation is only meaningful in their coordinate space.
     * The others get an equation that clips nothing.
     */
    public static void onProgramSetup(GlProgram program) {
        IEShader shader = (IEShader) program;
        int binding = shader.ip_getClippingUboBinding();
        if (binding == -1) {
            return;
        }
        
        fillEquationScratch();

        bindClippingBuffer(binding);
    }
    
    /**
     * The uniform block is bound outside of the render pass's own uniform tracking.
     * The encoder rebinds all of its uniforms whenever the pipeline changes,
     * so a stale binding of another program is never left behind.
     * The copy-write target is used for the upload, so the uniform buffer target of the encoder stays untouched.
     */
    private static void bindClippingBuffer(int binding) {
        if (clippingBuffer == 0) {
            clippingBuffer = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, clippingBuffer);
            GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, 32L, GL15.GL_DYNAMIC_DRAW);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        }
        
        if (!Arrays.equals(uploadedEquation, equationScratch)) {
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, clippingBuffer);
            GL15.glBufferSubData(GL31.GL_COPY_WRITE_BUFFER, 0L, equationScratch);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
            System.arraycopy(equationScratch, 0, uploadedEquation, 0, 8);
        }
        
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, binding, clippingBuffer);
    }
    
    /**
     * Writes the equation that the next draw clips with into the scratch array.
     * Draws that the plane is not meaningful for get an equation that clips nothing.
     */
    private static void fillEquationScratch() {
        boolean shouldClip = IPGlobal.enableClippingMechanism && isClippingEnabled && (
            forceApplyClipping ||
                isRenderingTerrain ||
                isRenderingParticles ||
                CrossPortalEntityRenderer.isRenderingEntityNormally ||
                CrossPortalEntityRenderer.isRenderingEntityProjection ||
                RenderStates.isRenderingPortalWeather
        );
        
        writeEquation(0, shouldClip ? activeClipPlaneEquationBeforeModelView : null);
        writeEquation(4, shouldClip && isSecondaryClippingEnabled ? secondaryClipPlaneEquationBeforeModelView : null);
    }
    
    /**
     * Writes four floats into the scratch array from the given offset.
     * A null equation writes one that clips nothing.
     */
    private static void writeEquation(int offset, double @Nullable [] equation) {
        if (equation != null) {
            for (int i = 0; i < 4; i++) {
                equationScratch[offset + i] = (float) equation[i];
            }
        }
        else {
            equationScratch[offset] = 0;
            equationScratch[offset + 1] = 0;
            equationScratch[offset + 2] = 0;
            equationScratch[offset + 3] = 1;
        }
    }
    
    private record VulkanClippingKey(
        float x, float y, float z, float w,
        float x2, float y2, float z2, float w2
    ) {}
    
    // A multiple of every uniform offset alignment that Vulkan devices report.
    private static final long VULKAN_UNIFORM_ALIGNMENT = 256L;
    
    private static final Map<VulkanClippingKey, GpuBufferSlice> vulkanClippingSlices = new HashMap<>();
    private static int vulkanClippingFrame = -1;
    
    /**
     * Returns a uniform slice that holds the equation for the draw that is about to happen.
     * Transient slices expire when the frame is submitted, so the cache is dropped every frame.
     */
    public static GpuBufferSlice getVulkanClippingSlice() {
        fillEquationScratch();
        
        if (vulkanClippingFrame != RenderStates.frameIndex) {
            vulkanClippingSlices.clear();
            vulkanClippingFrame = RenderStates.frameIndex;
        }
        
        VulkanClippingKey key = new VulkanClippingKey(
            equationScratch[0], equationScratch[1], equationScratch[2], equationScratch[3],
            equationScratch[4], equationScratch[5], equationScratch[6], equationScratch[7]
        );
        GpuBufferSlice slice = vulkanClippingSlices.get(key);
        if (slice != null && !slice.buffer().isClosed()) {
            return slice;
        }
        
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = stack.malloc(32);
            data.putFloat(key.x()).putFloat(key.y()).putFloat(key.z()).putFloat(key.w());
            data.putFloat(key.x2()).putFloat(key.y2()).putFloat(key.z2()).putFloat(key.w2());
            data.flip();
            
            slice = RenderSystem.getDevice().createCommandEncoder().transientMemory().uploadGpu(
                data, VULKAN_UNIFORM_ALIGNMENT, GpuBuffer.USAGE_UNIFORM
            );
        }
        
        vulkanClippingSlices.put(key, slice);
        return slice;
    }
}
