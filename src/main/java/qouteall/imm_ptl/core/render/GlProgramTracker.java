package qouteall.imm_ptl.core.render;

/**
 * Tracks the program that is bound in OpenGL.
 * Iris unbinds the program after its composite passes without telling the command encoder.
 * The encoder skips the bind when its cached program matches, so it must compare against this.
 */
public class GlProgramTracker {
    /**
     * Holds -1 until the first bind through the state manager.
     */
    public static int boundProgramId = -1;
}
