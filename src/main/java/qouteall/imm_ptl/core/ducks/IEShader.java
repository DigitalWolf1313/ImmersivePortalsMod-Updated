package qouteall.imm_ptl.core.ducks;

public interface IEShader {
    /**
     * Returns the uniform block binding of the clipping block, or -1 when the program has none.
     */
    int ip_getClippingUboBinding();
    
    int ip_getProgramId();
}
