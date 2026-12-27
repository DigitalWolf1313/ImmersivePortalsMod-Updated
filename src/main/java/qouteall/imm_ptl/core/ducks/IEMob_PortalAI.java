package qouteall.imm_ptl.core.ducks;

import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.mob_ai.MobPortalState;

public interface IEMob_PortalAI {
    @Nullable MobPortalState ip_getPortalState();
    
    void ip_setPortalState(MobPortalState state);
}
