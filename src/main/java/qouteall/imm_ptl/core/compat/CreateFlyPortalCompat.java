package qouteall.imm_ptl.core.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Environment(EnvType.CLIENT)
public class CreateFlyPortalCompat {
    public static final String CLIP_UNIFORM = "iportal_ClippingEquation";
    
    private static boolean enabledClipping;
    
    // Flywheel draws while the block entities are submitted, where the portal clipping can be disabled.
    public static void beginDraw() {
        if (PortalRendering.isRendering() && !FrontClipping.isClippingEnabled) {
            FrontClipping.setupInnerClipping(PortalRendering.getActiveClippingPlane(), new Matrix4f(), 0);
            enabledClipping = FrontClipping.isClippingEnabled;
        }
    }
    
    public static void endDraw() {
        if (enabledClipping) {
            FrontClipping.disableClipping();
            enabledClipping = false;
        }
    }
    
    public static String addClipping(String source) {
        String fullscreen = "gl_Position = vec4(vertices[gl_VertexID], 0, 1);";
        if (source.contains(fullscreen)) {
            return source.replace(fullscreen, fullscreen + " gl_ClipDistance[0] = 1.0;");
        }
        
        String main = "void _flw_main(";
        String position = "gl_Position = flw_viewProjection * flw_vertexPos;";
        if (!source.contains(main) || !source.contains(position)) {
            return source;
        }
        return source
            .replace(main, "uniform vec4 " + CLIP_UNIFORM + ";\n" + main)
            .replace(position, position
                + " gl_ClipDistance[0] = dot(vec4(flw_vertexPos.xyz - flw_cameraPos, 1.0), " + CLIP_UNIFORM + ");"
            );
    }
}
