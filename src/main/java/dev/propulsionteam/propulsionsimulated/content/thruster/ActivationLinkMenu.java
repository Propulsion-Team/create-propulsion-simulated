package dev.propulsionteam.propulsionsimulated.content.thruster;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.gui.menu.GhostItemMenu;
import dev.propulsionteam.propulsionsimulated.content.thruster.rcs_thruster.RcsThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.VectorRedstoneLinkBehaviour;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionMenuTypes;
import dev.ryanhcode.sable.Sable;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public class ActivationLinkMenu extends GhostItemMenu<SmartBlockEntity> {
    public static final int FREQUENCY_X = 92, FREQUENCY_Y = 22, FREQUENCY_STEP = 18;
    public static final int INVENTORY_X = 29, INVENTORY_Y = 68;

    public ActivationLinkMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf extraData) {
        super(type, id, inv, extraData);
    }

    public ActivationLinkMenu(MenuType<?> type, int id, Inventory inv, SmartBlockEntity thruster) {
        super(type, id, inv, thruster);
    }

    public static boolean open(Level level, BlockPos pos, Player player) {
        if (!player.isShiftKeyDown() || player.isSpectator() || !player.mayBuild()) return false;
        if (!(level.getBlockEntity(pos) instanceof SmartBlockEntity thruster) || link(thruster) == null)
            return false;
        if (player instanceof ServerPlayer serverPlayer)
            serverPlayer.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new ActivationLinkMenu(PropulsionMenuTypes.ACTIVATION_LINK.get(), id, inv, thruster),
                Component.translatable("gui.createpropulsion.activation_link.title")), pos);
        return true;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected SmartBlockEntity createOnClient(RegistryFriendlyByteBuf extraData) {
        return Minecraft.getInstance().level.getBlockEntity(extraData.readBlockPos()) instanceof SmartBlockEntity thruster
            ? thruster : null;
    }

    private static VectorRedstoneLinkBehaviour link(SmartBlockEntity thruster) {
        if (thruster instanceof RcsThrusterBlockEntity rcs) return rcs.getActivationLink();
        return thruster.getBehaviour(VectorRedstoneLinkBehaviour.ACTIVATION_TYPE);
    }

    @Override
    protected ItemStackHandler createGhostInventory() {
        ItemStackHandler inventory = new ItemStackHandler(2);
        VectorRedstoneLinkBehaviour link = contentHolder != null ? link(contentHolder) : null;
        if (link != null) {
            inventory.setStackInSlot(0, link.getFrequency(true).getStack().copy());
            inventory.setStackInSlot(1, link.getFrequency(false).getStack().copy());
        }
        return inventory;
    }

    @Override
    protected boolean allowRepeats() {
        return true;
    }

    @Override
    protected void addSlots() {
        addPlayerSlots(INVENTORY_X, INVENTORY_Y);
        for (int i = 0; i < 2; i++)
            addSlot(new SlotItemHandler(ghostInventory, i, FREQUENCY_X + i * FREQUENCY_STEP, FREQUENCY_Y));
    }

    @Override
    protected void saveData(SmartBlockEntity thruster) {
    }

    public void apply() {
        if (contentHolder == null || player.level().isClientSide) return;
        VectorRedstoneLinkBehaviour link = link(contentHolder);
        if (link == null) return;
        link.setFrequency(true, ghostInventory.getStackInSlot(0));
        link.setFrequency(false, ghostInventory.getStackInSlot(1));
    }

    @Override
    public boolean stillValid(Player player) {
        if (contentHolder == null || contentHolder.isRemoved()) return false;
        Level level = contentHolder.getLevel();
        BlockPos pos = contentHolder.getBlockPos();
        return level != null && level.getBlockEntity(pos) == contentHolder
            && player.position().distanceToSqr(Sable.HELPER.projectOutOfSubLevel(level, VecHelper.getCenterOf(pos))) <= 64.0;
    }
}
