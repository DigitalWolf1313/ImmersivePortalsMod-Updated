package qouteall.imm_ptl.core.compat.sodium_compatibility;

public interface IESodiumQueuedSectionStorage {
    /**
     * Ends the safe read phase and applies the queued section changes.
     * The end calls made by Sodium itself are ignored.
     */
    void ip_endSafeReadPhase();
}
