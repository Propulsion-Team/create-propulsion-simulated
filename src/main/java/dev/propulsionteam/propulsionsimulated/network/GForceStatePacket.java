package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.client.render.GForceEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record GForceStatePacket(boolean active, float load, float strain, float positive, float negative,
                                float blackout, float resistance) implements CustomPacketPayload {
    public static final GForceStatePacket CLEAR = new GForceStatePacket(false, 0, 0, 0, 0, 0, 0);
    public static final Type<GForceStatePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "g_force"));
    public static final StreamCodec<FriendlyByteBuf, GForceStatePacket> STREAM_CODEC =
            StreamCodec.ofMember(GForceStatePacket::write, buf -> new GForceStatePacket(buf.readBoolean(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(active);
        buf.writeFloat(load);
        buf.writeFloat(strain);
        buf.writeFloat(positive);
        buf.writeFloat(negative);
        buf.writeFloat(blackout);
        buf.writeFloat(resistance);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> GForceEffects.receive(this));
    }

    @Override
    public Type<GForceStatePacket> type() {
        return TYPE;
    }
}
