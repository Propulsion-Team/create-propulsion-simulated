package dev.propulsionteam.propulsionsimulated.assemblerstick.interaction;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.assemblerstick.item.ModItems;
import dev.propulsionteam.propulsionsimulated.assemblerstick.item.ToolMode;
import dev.propulsionteam.propulsionsimulated.assemblerstick.item.ToolState;
import dev.propulsionteam.propulsionsimulated.network.ToolSelectionPacket;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = CreatePropulsion.ID)
public final class CreativeToolHandler {
    private static final int COOLDOWN_TICKS = 10;
    private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();

    private CreativeToolHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(ModItems.CREATIVE_TOOL.get())) {
            return;
        }
        event.setCanceled(true);
        if (event.getLevel().isClientSide()) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        final boolean success = event.getEntity() instanceof final ServerPlayer player
                && !player.isSpectator()
                && use(player, event.getItemStack(), event.getPos());
        event.setCancellationResult(success ? InteractionResult.SUCCESS : InteractionResult.FAIL);
    }

    public static boolean use(final ServerPlayer player, final ItemStack stack, @Nullable final BlockPos clickedPos) {
        if (player.getCooldowns().isOnCooldown(stack.getItem())) {
            return false;
        }

        final ServerLevel level = player.serverLevel();
        final ToolState state = ToolState.of(stack);
        final long time = level.getGameTime();

        if (player.isShiftKeyDown()) {
            clearSelection(player);
            final ToolState switched = state.switched(time);
            stack.set(PropulsionDataComponents.CREATIVE_TOOL_STATE.get(), switched);
            player.displayClientMessage(Component.translatable("message.createpropulsion.creative_tool.mode", switched.mode().displayName()), true);
            player.getCooldowns().addCooldown(stack.getItem(), COOLDOWN_TICKS);
            return true;
        }

        final boolean success = switch (state.mode()) {
            case ASSEMBLER -> assemble(level, player, clickedPos);
            case MOVER, CLONER -> grabOrDrop(level, player, state.mode());
            case DELETER -> delete(level, player);
        };

        if (success) {
            stack.set(PropulsionDataComponents.CREATIVE_TOOL_STATE.get(), state.used(time));
            player.getCooldowns().addCooldown(stack.getItem(), COOLDOWN_TICKS);
        }
        return success;
    }

    private static boolean assemble(final ServerLevel level, final ServerPlayer player, @Nullable final BlockPos clickedPos) {
        if (clickedPos == null || !level.isLoaded(clickedPos)) {
            return false;
        }
        final SubLevel containing = Sable.HELPER.getContaining(level, clickedPos);
        if (containing instanceof final ServerSubLevel serverSubLevel) {
            return AssemblerStickInteractionHandler.tryDisassemble(level, player, serverSubLevel, clickedPos);
        }
        return AssemblerStickInteractionHandler.tryAssemble(level, player, clickedPos);
    }

    private static boolean grabOrDrop(final ServerLevel level, final ServerPlayer player, final ToolMode mode) {
        final Selection selection = SELECTIONS.get(player.getUUID());
        if (selection == null) {
            final ServerSubLevel target = lookedSubLevel(player);
            if (target == null) {
                return false;
            }
            final List<ServerSubLevel> group = SubLevelOperations.linkedGroup(target);
            if (tooLarge(level, player, group, mode)) {
                return false;
            }
            SELECTIONS.put(player.getUUID(), new Selection(level.dimension(), mode, target.getUniqueId()));
            PacketDistributor.sendToPlayer(player, new ToolSelectionPacket(group.stream().map(SubLevel::getUniqueId).toList()));
            player.displayClientMessage(Component.translatable("message.createpropulsion.creative_tool.selected", group.size()), true);
            return true;
        }

        final ServerSubLevel anchor = SubLevelOperations.find(level, selection.anchor());
        clearSelection(player);
        if (anchor == null || selection.mode() != mode || !selection.dimension().equals(level.dimension())) {
            return false;
        }
        final List<ServerSubLevel> group = SubLevelOperations.linkedGroup(anchor);
        if (tooLarge(level, player, group, mode)) {
            return false;
        }
        final Vec3 offset = ToolSelection.placementOffset(player, SubLevelOperations.bounds(group));
        try {
            if (mode == ToolMode.MOVER) {
                SubLevelOperations.move(level, group, offset);
            } else {
                SubLevelCloner.clone(level, group, offset);
            }
        } catch (final RuntimeException e) {
            LogUtils.getLogger().error("Creative tool failed to place sub-levels", e);
            player.displayClientMessage(Component.translatable("message.createpropulsion.creative_tool.failed"), true);
            return false;
        }
        return true;
    }

    private static boolean delete(final ServerLevel level, final ServerPlayer player) {
        final ServerSubLevel target = lookedSubLevel(player);
        if (target == null) {
            return false;
        }
        final List<ServerSubLevel> group = SubLevelOperations.linkedGroup(target);
        if (tooLarge(level, player, group, ToolMode.DELETER)) {
            return false;
        }
        SubLevelOperations.delete(level, group);
        return true;
    }

    private static boolean tooLarge(final ServerLevel level, final ServerPlayer player, final List<ServerSubLevel> group, final ToolMode mode) {
        final int maxBlocks = switch (mode) {
            case MOVER -> PropulsionConfig.CONTRAPTION_MOVER_MAX_BLOCKS.get();
            case CLONER -> PropulsionConfig.CONTRAPTION_CLONER_MAX_BLOCKS.get();
            default -> PropulsionConfig.CONTRAPTION_REMOVER_MAX_BLOCKS.get();
        };
        if (SubLevelOperations.exceeds(level, group, maxBlocks)) {
            player.displayClientMessage(Component.translatable("message.createpropulsion.creative_tool.too_large", maxBlocks), true);
            return true;
        }
        return false;
    }

    @Nullable
    private static ServerSubLevel lookedSubLevel(final ServerPlayer player) {
        final HitResult hit = player.pick(ToolSelection.RANGE, 1.0F, false);
        if (hit instanceof final BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                && Sable.HELPER.getContaining(player.serverLevel(), blockHit.getBlockPos()) instanceof final ServerSubLevel subLevel) {
            return subLevel;
        }
        player.displayClientMessage(Component.translatable("message.createpropulsion.creative_tool.no_target"), true);
        return null;
    }

    private static void clearSelection(final ServerPlayer player) {
        if (SELECTIONS.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, new ToolSelectionPacket(List.of()));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof final ServerPlayer player)) {
            return;
        }
        final Selection selection = SELECTIONS.get(player.getUUID());
        if (selection == null) {
            return;
        }
        final boolean holding = player.getMainHandItem().is(ModItems.CREATIVE_TOOL.get())
                || player.getOffhandItem().is(ModItems.CREATIVE_TOOL.get());
        if (!holding || !player.level().dimension().equals(selection.dimension())) {
            clearSelection(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        SELECTIONS.remove(event.getEntity().getUUID());
    }

    private record Selection(ResourceKey<Level> dimension, ToolMode mode, UUID anchor) {
    }
}
