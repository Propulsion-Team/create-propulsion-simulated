package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.content.thruster.ActivationLinkMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ActivationLinkApplyPacket() implements CustomPacketPayload {
    public static final ActivationLinkApplyPacket INSTANCE = new ActivationLinkApplyPacket();
    public static final Type<ActivationLinkApplyPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "activation_link_apply"));
    public static final StreamCodec<ByteBuf, ActivationLinkApplyPacket> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof ActivationLinkMenu menu
                && menu.stillValid(player))
                menu.apply();
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
