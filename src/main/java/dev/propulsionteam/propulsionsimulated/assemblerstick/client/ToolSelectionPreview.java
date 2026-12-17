package dev.propulsionteam.propulsionsimulated.assemblerstick.client;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.assemblerstick.interaction.ToolSelection;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class ToolSelectionPreview {
    private ToolSelectionPreview() {
    }

    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || ToolSelection.clientSelection.isEmpty()) {
            return;
        }
        final SubLevelContainer container = SubLevelContainer.getContainer(minecraft.level);
        final List<AABB> boxes = new ArrayList<>();
        AABB bounds = null;
        for (final UUID id : ToolSelection.clientSelection) {
            final SubLevel subLevel = container.getSubLevel(id);
            if (subLevel == null) {
                continue;
            }
            final BoundingBox3dc box = subLevel.boundingBox();
            final AABB aabb = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            boxes.add(aabb);
            bounds = bounds == null ? aabb : bounds.minmax(aabb);
        }
        if (bounds == null) {
            return;
        }
        final Vec3 offset = ToolSelection.placementOffset(minecraft.player, bounds);
        for (int i = 0; i < boxes.size(); i++) {
            Outliner.getInstance()
                    .showAABB("creative_tool_preview_" + i, boxes.get(i).move(offset))
                    .colored(0x6886C5)
                    .lineWidth(1 / 16F);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        ToolSelection.clientSelection = List.of();
    }
}
