package qouteall.imm_ptl.core.mob_ai;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The cross-portal memory of one mob. It is not saved. */
public class MobPortalState {
    @Nullable UUID targetId;
    
    /** The portal on the mob's side that leads to the target. */
    @Nullable Portal link;
    
    long lastSeen;
    long nextShortcutCheck;
    
    /** Until this time the mob wants to walk through the link. */
    long crossingUntil;
    
    /** Until this time the mob follows a target that just went through the link. */
    long followUntil;
    
    /** Until this time the mob can find a path while it is in the air. */
    long airPathUntil;
    
    /** Until this time a new attack goal keeps the arms of the mob raised. */
    long armsRaisedUntil;
    
    /** Until this time the target counts as having just come to the side of the mob. */
    long targetArrivedUntil;
    
    boolean inAiStep;
    final List<PortalProjection> projections = new ArrayList<>(2);
    
    @Nullable List<Portal> nearbyPortals;
    long nearbyPortalsExpiry;
    
    // The last target that was found through a portal, only valid during the current AI step.
    @Nullable LivingEntity scannedTarget;
    @Nullable Portal scannedPortal;
    
    void forget() {
        targetId = null;
        link = null;
        crossingUntil = 0;
        followUntil = 0;
        nextShortcutCheck = 0;
    }
}
