package dev.propulsionteam.propulsionsimulated.assemblerstick.interaction;

import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.platform.SableAssemblyPlatform;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import dev.simulated_team.simulated.content.entities.honey_glue.HoneyGlueEntity;
import dev.simulated_team.simulated.content.physics_staff.PhysicsStaffServerHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class SubLevelCloner {
    private SubLevelCloner() {
    }

    static void clone(final ServerLevel level, final List<ServerSubLevel> sources, final Vec3 offset) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final List<Copy> copies = new ArrayList<>();
        try {
            final Map<UUID, UUID> ids = new HashMap<>();
            final List<NbtRelocator.Region> regions = new ArrayList<>();
            for (final ServerSubLevel source : sources) {
                final Pose3d pose = new Pose3d(source.logicalPose());
                pose.position().add(offset.x, offset.y, offset.z);
                final ServerSubLevel target = (ServerSubLevel) container.allocateNewSubLevel(pose);
                final BoundingBox3i bounds = new BoundingBox3i(source.getPlot().getBoundingBox());
                final BlockPos shift = target.getPlot().getCenterBlock().offset(
                        -(bounds.minX() + bounds.maxX()) / 2,
                        -(bounds.minY() + bounds.maxY()) / 2,
                        -(bounds.minZ() + bounds.maxZ()) / 2);
                copies.add(new Copy(source, target, bounds, shift, new ArrayList<>()));
                regions.add(new NbtRelocator.Region(bounds, shift));
                ids.put(source.getUniqueId(), target.getUniqueId());
                if (source.getName() != null) {
                    target.setName(source.getName());
                }
                for (final BlockPos pos : SubLevelOperations.plotPositions(source)) {
                    final ServerRopeStrand strand = SubLevelOperations.ownedRope(level.getBlockEntity(pos));
                    if (strand != null) {
                        ids.put(strand.getUUID(), UUID.randomUUID());
                    }
                }
            }

            final NbtRelocator relocator = new NbtRelocator(regions, ids);
            copies.forEach(copy -> placeBlocks(level, copy));
            copies.forEach(copy -> loadBlockEntities(level, copy, relocator, offset));
            copies.forEach(copy -> notifyBlocks(level, copy));
            copies.forEach(copy -> copyEntities(level, copy, relocator));
            copies.forEach(copy -> finish(level, container, copy, offset));
            copies.forEach(copy -> reattachBearings(level, copy));
        } catch (final RuntimeException e) {
            for (final Copy copy : copies) {
                if (!copy.target().isRemoved()) {
                    container.removeSubLevel(copy.target(), SubLevelRemovalReason.REMOVED);
                }
            }
            throw e;
        }
    }

    private static void placeBlocks(final ServerLevel level, final Copy copy) {
        final ServerLevelPlot plot = copy.target().getPlot();
        SableAssemblyPlatform.INSTANCE.setIgnoreOnPlace(level, true);
        try {
            for (final BlockPos mutable : SubLevelOperations.plotPositions(copy.source())) {
                final BlockState state = level.getBlockState(mutable);
                if (state.isAir()) {
                    continue;
                }
                final BlockPos from = mutable.immutable();
                final BlockPos to = from.offset(copy.shift());
                final ChunkPos chunk = new ChunkPos(to);
                if (plot.getChunkHolder(plot.toLocal(chunk)) == null) {
                    plot.newEmptyChunk(chunk);
                }
                level.getChunkAt(to).setBlockState(to, state, false);
                copy.blocks().add(from);
            }
        } finally {
            SableAssemblyPlatform.INSTANCE.setIgnoreOnPlace(level, false);
        }
    }

    private static void loadBlockEntities(final ServerLevel level, final Copy copy, final NbtRelocator relocator, final Vec3 offset) {
        for (final BlockPos from : copy.blocks()) {
            final BlockEntity source = level.getBlockEntity(from);
            if (source == null) {
                continue;
            }
            final BlockPos to = from.offset(copy.shift());
            final CompoundTag tag = source.saveWithFullMetadata(level.registryAccess());
            relocator.relocate(tag);
            if (tag.contains("Strand")) {
                final ServerRopeStrand strand = ServerRopeStrand.CODEC.parse(NbtOps.INSTANCE, tag.get("Strand")).getOrThrow();
                strand.getPoints().forEach(point -> point.add(offset.x, offset.y, offset.z));
                tag.put("Strand", ServerRopeStrand.CODEC.encodeStart(NbtOps.INSTANCE, strand).getOrThrow());
            }
            BlockEntity target = level.getBlockEntity(to);
            if (target == null) {
                target = BlockEntity.loadStatic(to, level.getBlockState(to), tag, level.registryAccess());
                if (target == null) {
                    continue;
                }
                level.getChunkAt(to).setBlockEntity(target);
            }
            target.loadWithComponents(tag, level.registryAccess());
            target.setChanged();
        }
    }

    private static void notifyBlocks(final ServerLevel level, final Copy copy) {
        for (final BlockPos from : copy.blocks()) {
            final BlockPos to = from.offset(copy.shift());
            SubLevelAssemblyHelper.markAndNotifyBlock(level, to, level.getChunkAt(to),
                    Blocks.AIR.defaultBlockState(), level.getBlockState(to), 3, 512);
        }
    }

    private static void copyEntities(final ServerLevel level, final Copy copy, final NbtRelocator relocator) {
        final BoundingBox3i bounds = copy.bounds();
        final AABB area = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX() + 1, bounds.maxY() + 1, bounds.maxZ() + 1).inflate(2);
        final Vec3 shift = Vec3.atLowerCornerOf(copy.shift());
        for (final Entity entity : level.getEntitiesOfClass(Entity.class, area)) {
            if (entity instanceof Player || entity.isPassenger() || Sable.HELPER.getContaining(entity) != copy.source()) {
                continue;
            }
            if (entity instanceof SuperGlueEntity) {
                level.addFreshEntity(new SuperGlueEntity(level, entity.getBoundingBox().move(shift)));
                continue;
            }
            if (entity instanceof HoneyGlueEntity) {
                level.addFreshEntity(new HoneyGlueEntity(level, entity.getBoundingBox().move(shift)));
                continue;
            }
            final CompoundTag tag = new CompoundTag();
            if (!entity.save(tag)) {
                continue;
            }
            relocator.relocate(tag);
            final Entity created = EntityType.loadEntityRecursive(tag, level, loaded -> {
                loaded.setUUID(UUID.randomUUID());
                return loaded;
            });
            if (created != null) {
                final Vec3 position = entity.position().add(shift);
                created.moveTo(position.x, position.y, position.z, entity.getYRot(), entity.getXRot());
                level.addFreshEntityWithPassengers(created);
            }
        }
    }

    private static void finish(final ServerLevel level, final ServerSubLevelContainer container, final Copy copy, final Vec3 offset) {
        final ServerSubLevel source = copy.source();
        final ServerSubLevel target = copy.target();
        target.getPlot().updateBoundingBox();
        target.updateMergedMassData(1.0F);
        container.physicsSystem().getPipeline().onStatsChanged(target);

        final Vector3d rotationPoint = new Vector3d(target.logicalPose().rotationPoint())
                .sub(copy.shift().getX(), copy.shift().getY(), copy.shift().getZ());
        final Vector3d position = source.logicalPose().transformPosition(rotationPoint).add(offset.x, offset.y, offset.z);
        container.physicsSystem().getPipeline().teleport(target, position, source.logicalPose().orientation());
        target.updateLastPose();

        final PhysicsStaffServerHandler staff = PhysicsStaffServerHandler.get(level);
        if (staff.isLocked(source)) {
            staff.toggleLock(target.getUniqueId());
        }
    }

    private static void reattachBearings(final ServerLevel level, final Copy copy) {
        for (final BlockPos from : copy.blocks()) {
            if (level.getBlockEntity(from.offset(copy.shift())) instanceof final SwivelBearingBlockEntity bearing
                    && bearing.getSubLevelID() != null) {
                final ServerSubLevel plate = SubLevelOperations.find(level, bearing.getSubLevelID());
                if (plate != null) {
                    bearing.associatePlateWithParent();
                    bearing.reattachConstraint(plate, true);
                }
            }
        }
    }

    private record Copy(ServerSubLevel source, ServerSubLevel target, BoundingBox3i bounds, BlockPos shift, List<BlockPos> blocks) {
    }
}
