package dev.propulsionteam.propulsionsimulated.assemblerstick.item;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum ToolMode implements StringRepresentable {
    ASSEMBLER,
    MOVER,
    CLONER,
    DELETER;

    public static final StringRepresentable.EnumCodec<ToolMode> CODEC = StringRepresentable.fromEnum(ToolMode::values);

    public ToolMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public Component displayName() {
        return Component.translatable("item.createpropulsion.creative_tool.mode." + getSerializedName());
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
