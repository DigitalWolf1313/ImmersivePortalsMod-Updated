package qouteall.imm_ptl.core.ducks;

import qouteall.q_misc_util.backport.network.CustomPacketPayload;

public interface IECustomPayloadPacket {
    void ip_setPayload(CustomPacketPayload payload);
    
    CustomPacketPayload ip_getPayload();
}
