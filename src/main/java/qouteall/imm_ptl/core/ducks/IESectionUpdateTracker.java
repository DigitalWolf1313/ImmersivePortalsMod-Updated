package qouteall.imm_ptl.core.ducks;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface IESectionUpdateTracker {
    void ip_removeColumn(int chunkX, int chunkZ);
}
