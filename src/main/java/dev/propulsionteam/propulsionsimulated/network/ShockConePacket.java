package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.client.render.SonicBoomEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record ShockConePacket(UUID ship, Vec3 direction, float mach, float radius, float strength,
                              float soundSpeed, Vec3 crossing) implements CustomPacketPayload {
    public static final Type<ShockConePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "shock_cone"));
    public static final StreamCodec<FriendlyByteBuf, ShockConePacket> STREAM_CODEC =
            StreamCodec.ofMember(ShockConePacket::write, ShockConePacket::read);

    private static ShockConePacket read(FriendlyByteBuf buf) {
        return new ShockConePacket(buf.readUUID(), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean() ? buf.readVec3() : null);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(ship);
        buf.writeFloat((float) direction.x);
        buf.writeFloat((float) direction.y);
        buf.writeFloat((float) direction.z);
        buf.writeFloat(mach);
        buf.writeFloat(radius);
        buf.writeFloat(strength);
        buf.writeFloat(soundSpeed);
        buf.writeBoolean(crossing != null);
        if (crossing != null) buf.writeVec3(crossing);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> SonicBoomEffects.show(this));
    }

    @Override
    public Type<ShockConePacket> type() {
        return TYPE;
    }
}
