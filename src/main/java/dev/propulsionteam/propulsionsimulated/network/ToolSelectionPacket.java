package dev.propulsionteam.propulsionsimulated.network;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.assemblerstick.interaction.ToolSelection;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

public record ToolSelectionPacket(List<UUID> subLevels) implements CustomPacketPayload {
    public static final Type<ToolSelectionPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "tool_selection"));
    public static final StreamCodec<ByteBuf, ToolSelectionPacket> STREAM_CODEC = UUIDUtil.STREAM_CODEC
            .apply(ByteBufCodecs.list())
            .map(ToolSelectionPacket::new, ToolSelectionPacket::subLevels);

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> ToolSelection.clientSelection = subLevels);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
