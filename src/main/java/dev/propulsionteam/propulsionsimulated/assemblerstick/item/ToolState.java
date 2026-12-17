package dev.propulsionteam.propulsionsimulated.assemblerstick.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionDataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

public record ToolState(ToolMode mode, ToolMode previous, long switchTime, long useTime) {
    public static final ToolState DEFAULT = new ToolState(ToolMode.ASSEMBLER, ToolMode.ASSEMBLER, -1000L, -1000L);

    public static final Codec<ToolState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ToolMode.CODEC.fieldOf("mode").forGetter(ToolState::mode),
            ToolMode.CODEC.fieldOf("previous").forGetter(ToolState::previous),
            Codec.LONG.fieldOf("switch_time").forGetter(ToolState::switchTime),
            Codec.LONG.fieldOf("use_time").forGetter(ToolState::useTime)
    ).apply(instance, ToolState::new));

    public static final StreamCodec<ByteBuf, ToolState> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public static ToolState of(final ItemStack stack) {
        return stack.getOrDefault(PropulsionDataComponents.CREATIVE_TOOL_STATE.get(), DEFAULT);
    }

    public ToolState switched(final long time) {
        return new ToolState(mode.next(), mode, time, useTime);
    }

    public ToolState used(final long time) {
        return new ToolState(mode, previous, switchTime, time);
    }
}
