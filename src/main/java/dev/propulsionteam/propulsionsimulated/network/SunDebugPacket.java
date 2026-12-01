package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.client.LidarDebugRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SunDebugPacket(long holder, float[] starts, float[] ends, byte[] kinds) implements CustomPacketPayload {
    public static final Type<SunDebugPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "sun_debug"));
    public static final StreamCodec<FriendlyByteBuf, SunDebugPacket> STREAM_CODEC =
            StreamCodec.ofMember(SunDebugPacket::write, SunDebugPacket::read);

    private static SunDebugPacket read(FriendlyByteBuf buf) {
        long holder = buf.readLong();
        byte[] kinds = buf.readByteArray();
        float[] starts = new float[kinds.length * 3];
        float[] ends = new float[kinds.length * 3];
        for (int i = 0; i < starts.length; i++) starts[i] = buf.readFloat();
        for (int i = 0; i < ends.length; i++) ends[i] = buf.readFloat();
        return new SunDebugPacket(holder, starts, ends, kinds);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(holder);
        buf.writeByteArray(kinds);
        for (float f : starts) buf.writeFloat(f);
        for (float f : ends) buf.writeFloat(f);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> LidarDebugRenderer.showRays(starts, ends, kinds));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
