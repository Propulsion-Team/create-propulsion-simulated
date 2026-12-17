package dev.propulsionteam.propulsionsimulated.assemblerstick.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.item.render.CustomRenderedItemModel;
import com.simibubi.create.foundation.item.render.CustomRenderedItemModelRenderer;
import com.simibubi.create.foundation.item.render.PartialItemModelRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.assemblerstick.item.ToolMode;
import dev.propulsionteam.propulsionsimulated.assemblerstick.item.ToolState;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class CreativeToolRenderer extends CustomRenderedItemModelRenderer {
    private static final float IDLE_DEGREES_PER_TICK = 2.0F;
    private static final float USE_SPIN_DEGREES = 1080.0F;
    private static final float USE_SPIN_TICKS = 30.0F;
    private static final float SWITCH_TICKS = 10.0F;
    private static final float HEAD_BASE_Y = 16.0F;

    private static final PartialModel HANDLE = partial("handle");
    private static final PartialModel[] HEADS = {
            partial("head_assembler"), partial("head_mover"), partial("head_cloner"), partial("head_deleter")
    };
    private static final float[] PIVOT_X = {8.0F, 8.97F, 8.0F, 8.0F};
    private static final Part[] MOVER_PARTS = {
            new Part(partial("head_mover_part0"), 7.58778F, 12.00533F, 7.98934F, -90, 45, 0),
            new Part(partial("head_mover_part1"), 7.58778F, 12.00533F, 7.98934F, -45, 45, 0),
            new Part(partial("head_mover_part2"), 7.58778F, 12.00533F, 7.98934F, 90, 45, 180),
            new Part(partial("head_mover_part3"), 7.58778F, 12.00533F, 7.98934F, 135, 45, 180)
    };

    private static PartialModel partial(final String name) {
        return PartialModel.of(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "item/creative_tool/" + name));
    }

    @Override
    protected void render(final ItemStack stack, final CustomRenderedItemModel model, final PartialItemModelRenderer renderer,
                          final ItemDisplayContext context, final PoseStack poseStack, final MultiBufferSource buffer,
                          final int light, final int overlay) {
        renderer.render(HANDLE.get(), Sheets.cutoutBlockSheet(), light);

        final Level level = Minecraft.getInstance().level;
        final double time = level == null ? AnimationTickHolder.getRenderTime()
                : level.getGameTime() + AnimationTickHolder.getPartialTicks();
        final ToolState state = ToolState.of(stack);

        final float spinProgress = Mth.clamp((float) (time - state.useTime()) / USE_SPIN_TICKS, 0.0F, 1.0F);
        final float remaining = 1.0F - spinProgress;
        final float angle = (float) (time * IDLE_DEGREES_PER_TICK % 360.0)
                + USE_SPIN_DEGREES * (1.0F - remaining * remaining * remaining);

        final float switchProgress = Mth.clamp((float) (time - state.switchTime()) / SWITCH_TICKS, 0.0F, 1.0F);
        final ToolMode mode = switchProgress < 0.5F ? state.previous() : state.mode();
        final float scale = Math.abs(switchProgress * 2.0F - 1.0F);

        final float pivotX = (PIVOT_X[mode.ordinal()] - 8.0F) / 16.0F;
        final float baseY = (HEAD_BASE_Y - 8.0F) / 16.0F;

        poseStack.pushPose();
        poseStack.translate(pivotX, baseY, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(angle));
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-pivotX, -baseY, 0.0F);
        renderer.render(HEADS[mode.ordinal()].get(), Sheets.cutoutBlockSheet(), light);
        if (mode == ToolMode.MOVER) {
            for (final Part part : MOVER_PARTS) {
                part.render(renderer, poseStack, light);
            }
        }
        poseStack.popPose();
    }

    private record Part(PartialModel model, float x, float y, float z, float rotationX, float rotationY, float rotationZ) {
        private void render(final PartialItemModelRenderer renderer, final PoseStack poseStack, final int light) {
            final float originX = (x - 8.0F) / 16.0F;
            final float originY = (y - 8.0F) / 16.0F;
            final float originZ = (z - 8.0F) / 16.0F;
            poseStack.pushPose();
            poseStack.translate(originX, originY, originZ);
            poseStack.mulPose(Axis.ZP.rotationDegrees(rotationZ));
            poseStack.mulPose(Axis.YP.rotationDegrees(rotationY));
            poseStack.mulPose(Axis.XP.rotationDegrees(rotationX));
            poseStack.translate(-originX, -originY, -originZ);
            renderer.render(model.get(), Sheets.cutoutBlockSheet(), light);
            poseStack.popPose();
        }
    }
}
