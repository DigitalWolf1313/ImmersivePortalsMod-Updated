package qouteall.imm_ptl.core.mixin.common.networking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IECustomPayloadPacket;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.q_misc_util.backport.network.CustomPacketPayload;

@Mixin(ClientboundCustomPayloadPacket.class)
public class MixinClientboundCustomPayloadPacket implements IECustomPayloadPacket {
    @Shadow
    @Final
    private ResourceLocation identifier;
    
    @Shadow
    @Final
    private FriendlyByteBuf data;
    
    // The redirected payload is only attached to redirected packets.
    @Unique
    private CustomPacketPayload ip_payload;
    
    // Redirected packets can be larger than the vanilla limit.
    @ModifyConstant(
        method = "<init>(Lnet/minecraft/network/FriendlyByteBuf;)V",
        constant = @Constant(intValue = 1048576),
        // Other mods may also modify this constant.
        require = 0
    )
    private int ip_modifySizeLimitWhenReading(int oldValue) {
        return 233333333;
    }
    
    @Inject(
        method = "<init>(Lnet/minecraft/network/FriendlyByteBuf;)V",
        at = @At("RETURN")
    )
    private void ip_readRedirectedPayload(FriendlyByteBuf buffer, CallbackInfo ci) {
        if (PacketRedirection.payloadId.equals(identifier)) {
            // The slice has its own reader index, so the data buffer is not consumed.
            ip_payload = PacketRedirection.Payload.read(new FriendlyByteBuf(data.slice()));
        }
    }
    
    @Inject(
        method = "write",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/FriendlyByteBuf;writeBytes(Lio/netty/buffer/ByteBuf;)Lio/netty/buffer/ByteBuf;"
        ),
        cancellable = true
    )
    private void ip_writeRedirectedPayload(FriendlyByteBuf buffer, CallbackInfo ci) {
        if (ip_payload instanceof PacketRedirection.Payload redirectPayload) {
            redirectPayload.write(buffer);
            ci.cancel();
        }
    }
    
    // This runs before Fabric API tries to handle the packet.
    @Inject(
        method = "handle(Lnet/minecraft/network/protocol/game/ClientGamePacketListener;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void ip_onHandle(ClientGamePacketListener listener, CallbackInfo ci) {
        if (ip_payload instanceof PacketRedirection.Payload redirectPayload) {
            redirectPayload.handle(listener);
            ci.cancel();
        }
    }
    
    @Override
    public void ip_setPayload(CustomPacketPayload payload) {
        ip_payload = payload;
    }
    
    @Override
    public CustomPacketPayload ip_getPayload() {
        return ip_payload;
    }
}
