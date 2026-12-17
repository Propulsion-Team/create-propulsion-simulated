package dev.propulsionteam.propulsionsimulated.assemblerstick.interaction;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import dev.simulated_team.simulated.content.physics_staff.PhysicsStaffServerHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class SubLevelOperations {
    private SubLevelOperations() {
    }

    @Nullable
    static ServerSubLevel find(final ServerLevel level, final UUID id) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        return container != null && container.getSubLevel(id) instanceof final ServerSubLevel subLevel && !subLevel.isRemoved()
                ? subLevel
                : null;
    }

    static List<ServerSubLevel> linkedGroup(final ServerSubLevel anchor) {
        final List<ServerSubLevel> group = new ArrayList<>();
        for (final SubLevel subLevel : SubLevelHelper.getConnectedChain(anchor)) {
            if (subLevel instanceof final ServerSubLevel serverSubLevel && !serverSubLevel.isRemoved()) {
                group.add(serverSubLevel);
            }
        }
        return group;
    }

    static AABB bounds(final List<ServerSubLevel> group) {
        AABB result = null;
        for (final ServerSubLevel subLevel : group) {
            final BoundingBox3dc box = subLevel.boundingBox();
            final AABB aabb = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            result = result == null ? aabb : result.minmax(aabb);
        }
        return result;
    }

    static Iterable<BlockPos> plotPositions(final ServerSubLevel subLevel) {
        final BoundingBox3ic box = subLevel.getPlot().getBoundingBox();
        return BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    static boolean exceeds(final ServerLevel level, final List<ServerSubLevel> group, final int maxBlocks) {
        int count = 0;
        for (final ServerSubLevel subLevel : group) {
            for (final BlockPos pos : plotPositions(subLevel)) {
                if (!level.getBlockState(pos).isAir() && ++count > maxBlocks) {
                    return true;
                }
            }
        }
        return false;
    }

    @Nullable
    static ServerRopeStrand ownedRope(@Nullable final BlockEntity blockEntity) {
        if (!(blockEntity instanceof final SmartBlockEntity smart)) {
            return null;
        }
        final RopeStrandHolderBehavior behaviour = smart.getBehaviour(RopeStrandHolderBehavior.TYPE);
        return behaviour != null && behaviour.ownsRope() ? behaviour.getOwnedStrand() : null;
    }

    static void move(final ServerLevel level, final List<ServerSubLevel> group, final Vec3 offset) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final SubLevelPhysicsSystem physics = container.physicsSystem();
        final PhysicsPipeline pipeline = physics.getPipeline();
        final PhysicsStaffServerHandler staff = PhysicsStaffServerHandler.get(level);
        final List<ServerSubLevel> locked = group.stream().filter(staff::isLocked).toList();
        locked.forEach(subLevel -> staff.toggleLock(subLevel.getUniqueId()));

        for (final ServerSubLevel subLevel : group) {
            for (final BlockPos pos : plotPositions(subLevel)) {
                final BlockEntity blockEntity = level.getBlockEntity(pos);
                final ServerRopeStrand strand = ownedRope(blockEntity);
                if (strand == null) {
                    continue;
                }
                if (strand.isActive()) {
                    strand.updatePose();
                    physics.removeObject(strand);
                }
                strand.getPoints().forEach(point -> point.add(offset.x, offset.y, offset.z));
                blockEntity.setChanged();
            }
        }

        group.forEach(pipeline::resetVelocity);
        for (final ServerSubLevel subLevel : group) {
            pipeline.teleport(subLevel,
                    new Vector3d(subLevel.logicalPose().position()).add(offset.x, offset.y, offset.z),
                    subLevel.logicalPose().orientation());
        }
        locked.forEach(subLevel -> staff.toggleLock(subLevel.getUniqueId()));
    }

    static void delete(final ServerLevel level, final List<ServerSubLevel> group) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final PhysicsStaffServerHandler staff = PhysicsStaffServerHandler.get(level);
        for (final ServerSubLevel subLevel : group) {
            if (staff.isLocked(subLevel)) {
                staff.toggleLock(subLevel.getUniqueId());
            }
            container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
        }
    }
}
