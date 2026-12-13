package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.ARBSeparateShaderObjects;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL41;
import org.lwjgl.opengl.GLCapabilities;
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
            GL11.glDisable(GL11.GL_CLIP_PLANE1);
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
            GL11.glEnable(GL11.GL_CLIP_PLANE1);
            isSecondaryClippingEnabled = true;
        }
    }
    
    public static void disableClipping() {
        disableSecondaryClipping();
        if (IPGlobal.enableClippingMechanism) {
            if (isClippingEnabled) {
                GL11.glDisable(GL11.GL_CLIP_PLANE0);
                isClippingEnabled = false;
            }
        }
    }
    
    private static void enableClipping() {
        if (IPGlobal.enableClippingMechanism) {
            if (!isClippingEnabled) {
                GL11.glEnable(GL11.GL_CLIP_PLANE0);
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
        
        Vec3 cameraPos = client.gameRenderer.getMainCamera().position();
        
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
     * Called by the command encoder mixin after a program is set up for a draw.
     * Only some kinds of draws are clipped, as the plane equation is only meaningful in their coordinate space.
     * The others get an equation that clips nothing.
     */
    public static void onProgramSetup(GlProgram program) {
        IEShader shader = (IEShader) program;
        int uniformLocation = shader.ip_getClippingEquationUniformLocation();
        if (uniformLocation == -1) {
            return;
        }
        
        boolean shouldClip = IPGlobal.enableClippingMechanism && isClippingEnabled && (
            forceApplyClipping ||
                isRenderingTerrain ||
                isRenderingParticles ||
                CrossPortalEntityRenderer.isRenderingEntityNormally ||
                CrossPortalEntityRenderer.isRenderingEntityProjection ||
                RenderStates.isRenderingPortalWeather
        );
        
        if (shouldClip && activeClipPlaneEquationBeforeModelView != null) {
            double[] equation = activeClipPlaneEquationBeforeModelView;
            setClippingUniform(
                shader, uniformLocation,
                (float) equation[0], (float) equation[1],
                (float) equation[2], (float) equation[3]
            );
        }
        else {
            setClippingUniform(shader, uniformLocation, 0, 0, 0, 1);
        }
        
        int secondaryLocation = shader.ip_getSecondaryClippingEquationUniformLocation();
        if (secondaryLocation != -1) {
            if (shouldClip && isSecondaryClippingEnabled && secondaryClipPlaneEquationBeforeModelView != null) {
                double[] secondary = secondaryClipPlaneEquationBeforeModelView;
                setClippingUniform(
                    shader, secondaryLocation,
                    (float) secondary[0], (float) secondary[1],
                    (float) secondary[2], (float) secondary[3]
                );
            }
            else {
                setClippingUniform(shader, secondaryLocation, 0, 0, 0, 1);
            }
        }
    }
    
    /**
     * Shader setting can happen while another program, or no program, is bound.
     * Iris leaves no program bound, so a plain glUniform call raises GL_INVALID_OPERATION.
     * The core profile context may report less than OpenGL 4.1, so direct program access is not always available.
     * Then the target program is bound temporarily and the previously bound program is restored.
     */
    private static void setClippingUniform(
        IEShader shader, int location, float x, float y, float z, float w
    ) {
        int programId = shader.ip_getProgramId();
        GLCapabilities caps = GL.getCapabilities();
        
        if (caps.OpenGL41) {
            GL41.glProgramUniform4f(programId, location, x, y, z, w);
        }
        else if (caps.GL_ARB_separate_shader_objects) {
            ARBSeparateShaderObjects.glProgramUniform4f(programId, location, x, y, z, w);
        }
        else {
            int previousProgram = GL20.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            if (previousProgram != programId) {
                GL20.glUseProgram(programId);
            }
            GL20.glUniform4f(location, x, y, z, w);
            if (previousProgram != programId) {
                GL20.glUseProgram(previousProgram);
            }
        }
    }
}