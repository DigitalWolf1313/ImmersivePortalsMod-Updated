package qouteall.imm_ptl.core.ducks;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollection;

@Environment(EnvType.CLIENT)
public interface IESubmitNodeStorage {
    Int2ObjectAVLTreeMap<SubmitNodeCollection> ip_getSubmitsPerOrder();
    
    void ip_setSubmitsPerOrder(Int2ObjectAVLTreeMap<SubmitNodeCollection> submitsPerOrder);
}
