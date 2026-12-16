package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

final class HullCache {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Executor WORKER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("Propulsion hull builder").daemon().factory());
    private static final Semaphore SLOTS = new Semaphore(2);

    private CompletableFuture<List<HullBuilder.Panel>> pending;
    private long nextBuild;
    boolean dirty = true;
    List<HullBuilder.Panel> panels;

    void update(LevelPlot plot, long tick) {
        if (pending != null) {
            if (!pending.isDone()) return;
            List<HullBuilder.Panel> result = pending.join();
            pending = null;
            if (result == null) {
                dirty = true;
                nextBuild = tick + 100;
            } else {
                panels = result;
            }
        }
        if (!dirty || tick < nextBuild || !SLOTS.tryAcquire()) return;
        try {
            List<HullBuilder.Box> snapshot = capture(plot);
            pending = CompletableFuture.supplyAsync(() -> HullBuilder.build(snapshot), WORKER)
                    .handle((result, error) -> {
                        SLOTS.release();
                        if (error != null) LOGGER.warn("Failed to build aerodynamic hull", error);
                        return result;
                    });
            dirty = false;
            nextBuild = tick + 5;
        } catch (RuntimeException error) {
            SLOTS.release();
            nextBuild = tick + 100;
            LOGGER.warn("Failed to capture aerodynamic hull", error);
        }
    }

    private static List<HullBuilder.Box> capture(LevelPlot plot) {
        List<HullBuilder.Box> boxes = new ArrayList<>();
        var view = plot.getEmbeddedLevelAccessor();
        BlockPos origin = plot.getCenterBlock();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var holder : plot.getLoadedChunks()) {
            var chunk = holder.getChunk();
            if (chunk == null) continue;
            var sections = chunk.getSections();
            for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
                var section = sections[sectionIndex];
                if (section == null || section.hasOnlyAir()) continue;
                int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                for (int index = 0; index < 4096; index++) {
                    int x = index & 15, y = index >> 8, z = (index >> 4) & 15;
                    var state = section.getBlockState(x, y, z);
                    if (state.isAir()) continue;
                    int px = chunk.getPos().getMinBlockX() + x;
                    int py = baseY + y;
                    int pz = chunk.getPos().getMinBlockZ() + z;
                    pos.set(px - origin.getX(), py - origin.getY(), pz - origin.getZ());
                    var shape = state.getCollisionShape(view, pos);
                    boolean wing = state.getBlock() instanceof BlockSubLevelLiftProvider;
                    if (shape.isEmpty() && wing) shape = state.getShape(view, pos);
                    shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                        if (x1 > x0 && y1 > y0 && z1 > z0 && Double.isFinite(x1 - x0 + (y1 - y0) + (z1 - z0))) {
                            boxes.add(new HullBuilder.Box(new AABB(px + x0, py + y0, pz + z0,
                                    px + x1, py + y1, pz + z1), wing));
                        }
                    });
                }
            }
        }
        return List.copyOf(boxes);
    }
}
