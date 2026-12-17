package dev.propulsionteam.propulsionsimulated.assemblerstick.interaction;

import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

record NbtRelocator(List<Region> regions, Map<UUID, UUID> ids) {
    private static final String[][] POSITION_KEYS = {{"X", "Y", "Z"}, {"x", "y", "z"}, {"TileX", "TileY", "TileZ"}};

    void relocate(final CompoundTag tag) {
        for (final String key : new ArrayList<>(tag.getAllKeys())) {
            tag.put(key, visit(tag.get(key)));
        }
        for (final String[] keys : POSITION_KEYS) {
            if (tag.contains(keys[0], Tag.TAG_INT) && tag.contains(keys[1], Tag.TAG_INT) && tag.contains(keys[2], Tag.TAG_INT)) {
                final BlockPos moved = move(new BlockPos(tag.getInt(keys[0]), tag.getInt(keys[1]), tag.getInt(keys[2])));
                if (moved != null) {
                    tag.putInt(keys[0], moved.getX());
                    tag.putInt(keys[1], moved.getY());
                    tag.putInt(keys[2], moved.getZ());
                }
            }
        }
    }

    private Tag visit(final Tag tag) {
        if (tag instanceof final CompoundTag compound) {
            relocate(compound);
        } else if (tag instanceof final ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                list.set(i, visit(list.get(i)));
            }
        } else if (tag instanceof final IntArrayTag array) {
            final int[] values = array.getAsIntArray();
            if (values.length == 3) {
                final BlockPos moved = move(new BlockPos(values[0], values[1], values[2]));
                if (moved != null) {
                    return new IntArrayTag(new int[]{moved.getX(), moved.getY(), moved.getZ()});
                }
            } else if (values.length == 4) {
                final UUID mapped = ids.get(UUIDUtil.uuidFromIntArray(values));
                if (mapped != null) {
                    return new IntArrayTag(UUIDUtil.uuidToIntArray(mapped));
                }
            }
        } else if (tag instanceof final LongTag packed) {
            final BlockPos moved = move(BlockPos.of(packed.getAsLong()));
            if (moved != null) {
                return LongTag.valueOf(moved.asLong());
            }
        } else if (tag instanceof final StringTag string) {
            for (final Map.Entry<UUID, UUID> entry : ids.entrySet()) {
                if (entry.getKey().toString().equals(string.getAsString())) {
                    return StringTag.valueOf(entry.getValue().toString());
                }
            }
        }
        return tag;
    }

    @Nullable
    private BlockPos move(final BlockPos pos) {
        for (final Region region : regions) {
            final BoundingBox3i box = region.bounds();
            if (pos.getX() >= box.minX() - 1 && pos.getX() <= box.maxX() + 1
                    && pos.getY() >= box.minY() - 1 && pos.getY() <= box.maxY() + 1
                    && pos.getZ() >= box.minZ() - 1 && pos.getZ() <= box.maxZ() + 1) {
                return pos.offset(region.offset());
            }
        }
        return null;
    }

    record Region(BoundingBox3i bounds, BlockPos offset) {
    }
}
