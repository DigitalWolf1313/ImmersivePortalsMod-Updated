package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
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
    private static double[] secondaryClipPlaneAfterModelView;
    
    public static boolean isSecondaryClippingEnabled = false;
    
    public static final double ADJUSTMENT = 0.01;
    
    public static void disableSecondaryClipping() {
        if (isSecondaryClippingEnabled) {
            GL11.glDisable(GL11.GL_CLIP_PLANE1);
            isSecondaryClippingEnabled = false;
        }
        secondaryClipPlaneEquationBeforeModelView = null;
        secondaryClipPlaneAfterModelView = null;
    }
    
    /**
     * Clips the entity by the outer clipping plane of the portal in addition to the primary plane.
     * Does nothing when the primary plane is not enabled, because then the single-plane path is used instead.
     */
    public static void setupSecondaryOuterClipping(PoseStack matrixStack, Portal portal) {
        if (!IPCGlobal.useFrontClipping || !IPGlobal.enableClippingMechanism || !isClippingEnabled) {
            return;
        }
        
        double[] equation = getClipEquationOuter(portal);
        if (equation == null) {
            disableSecondaryClipping();
            return;
        }
        
        secondaryClipPlaneEquationBeforeModelView = equation;
        secondaryClipPlaneAfterModelView = transformClipEquation(equation, matrixStack.last().pose());
        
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
    
    /**
     * Clips particles at the portal plane, so particles close to the plane can be drawn.
     * Shaderpack particle shaders do not write the clip distance, so clipping stays off for them.
     */
    public static void beginParticleClipping() {
        if (!PortalRendering.isRendering() || IrisInterface.invoker.isShaders()) {
            return;
        }
        
        setupInnerClipping(
            PortalRendering.getActiveClippingPlane(), RenderSystem.getModelViewMatrix(), 0
        );
        RenderStates.isRenderingPortalParticles = true;
    }
    
    public static void endParticleClipping() {
        if (RenderStates.isRenderingPortalParticles) {
            RenderStates.isRenderingPortalParticles = false;
            disableClipping();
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
        if (!IPCGlobal.useFrontClipping) {
            return;
        }
        
        double[] clipEquationOuter = getClipEquationOuter(portal);
        
        if (clipEquationOuter != null) {
            activeClipPlaneEquationBeforeModelView = clipEquationOuter;
            activeClipPlaneAfterModelView = transformClipEquation(
                activeClipPlaneEquationBeforeModelView, matrixStack.last().pose()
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
        
        Vec3 cameraPos = client.gameRenderer.getMainCamera().getPosition();
        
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
    
    public static void updateClippingEquationUniformForCurrentShader(
        boolean isRenderingEntities
    ) {
        if (!IPGlobal.enableClippingMechanism) {
            return;
        }
        
        ShaderInstance shader = RenderSystem.getShader();
        
        if (shader == null) {
            return;
        }
        
        Uniform clippingEquationUniform = ((IEShader) shader).ip_getClippingEquationUniform();
        if (clippingEquationUniform != null) {
            if (isClippingEnabled) {
                double[] equation = activeClipPlaneEquationBeforeModelView;
//                double[] equation = isRenderingEntities ? activeClipPlaneAfterModelView : activeClipPlaneEquationBeforeModelView;
                clippingEquationUniform.set(
                    (float) equation[0], (float) equation[1],
                    (float) equation[2], (float) equation[3]
                );
            }
            else {
                clippingEquationUniform.set(0f, 0f, 0f, 1f);
            }
        }
        
        Uniform secondaryUniform = ((IEShader) shader).ip_getSecondaryClippingEquationUniform();
        if (secondaryUniform != null) {
            double[] secondary = isClippingEnabled && isSecondaryClippingEnabled && isRenderingEntities ?
                secondaryClipPlaneAfterModelView : null;
            if (secondary != null) {
                secondaryUniform.set(
                    (float) secondary[0], (float) secondary[1],
                    (float) secondary[2], (float) secondary[3]
                );
            }
            else {
                secondaryUniform.set(0f, 0f, 0f, 1f);
            }
        }
    }
    
    public static void unsetClippingUniform() {
        if (!IPGlobal.enableClippingMechanism) {
            return;
        }
        
        ShaderInstance shader = RenderSystem.getShader();
        
        if (shader == null) {
            return;
        }
        
        Uniform clippingEquationUniform = ((IEShader) shader).ip_getClippingEquationUniform();
        if (clippingEquationUniform != null) {
            clippingEquationUniform.set(0f, 0f, 0f, 1f);
        }
        
        Uniform secondaryUniform = ((IEShader) shader).ip_getSecondaryClippingEquationUniform();
        if (secondaryUniform != null) {
            secondaryUniform.set(0f, 0f, 0f, 1f);
        }
    }
}
