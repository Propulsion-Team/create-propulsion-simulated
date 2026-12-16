package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.client.render.SonicBoomEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;

public record SonicBoomPacket(@Nullable Vec3 origin, float volume, float pitch) implements CustomPacketPayload {
    public static final Type<SonicBoomPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "sonic_boom"));
    public static final StreamCodec<FriendlyByteBuf, SonicBoomPacket> STREAM_CODEC =
            StreamCodec.ofMember(SonicBoomPacket::write, buf -> new SonicBoomPacket(
                    buf.readBoolean() ? buf.readVec3() : null, buf.readFloat(), buf.readFloat()));

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(origin != null);
        if (origin != null) buf.writeVec3(origin);
        buf.writeFloat(volume);
        buf.writeFloat(pitch);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> SonicBoomEffects.play(this));
    }

    @Override
    public Type<SonicBoomPacket> type() {
        return TYPE;
    }
}
