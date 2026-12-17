package dev.propulsionteam.propulsionsimulated.assemblerstick.interaction;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public final class ToolSelection {
    public static final double RANGE = 64.0;
    private static final double AIR_DISTANCE = 6.0;

    public static volatile List<UUID> clientSelection = List.of();

    private ToolSelection() {
    }

    public static Vec3 placementOffset(final Player player, final AABB bounds) {
        final HitResult hit = player.pick(RANGE, 1.0F, false);
        final Vec3 center;
        if (hit instanceof final BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            final SubLevel subLevel = Sable.HELPER.getContaining(player.level(), blockHit.getBlockPos());
            Vec3 normal = Vec3.atLowerCornerOf(blockHit.getDirection().getNormal());
            if (subLevel != null) {
                normal = subLevel.logicalPose().transformNormal(normal);
            }
            final double support = Math.abs(normal.x) * bounds.getXsize() / 2
                    + Math.abs(normal.y) * bounds.getYsize() / 2
                    + Math.abs(normal.z) * bounds.getZsize() / 2;
            center = Sable.HELPER.projectOutOfSubLevel(player.level(), hit.getLocation()).add(normal.scale(support));
        } else {
            final double radius = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize())) / 2;
            center = player.getEyePosition().add(player.getLookAngle().scale(AIR_DISTANCE + radius));
        }
        return center.subtract(bounds.getCenter());
    }
}
