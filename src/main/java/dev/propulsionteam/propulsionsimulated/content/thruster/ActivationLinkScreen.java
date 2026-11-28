package dev.propulsionteam.propulsionsimulated.content.thruster;

import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.network.ActivationLinkApplyPacket;
import net.createmod.catnip.gui.widget.AbstractSimiWidget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;


public class ActivationLinkScreen extends AbstractSimiContainerScreen<ActivationLinkMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "textures/gui/activation_link.png");
    private static final String KEY = "gui." + CreatePropulsion.ID + ".activation_link.";
    private static final int WIDTH = 218, HEIGHT = 46;
    private static final int TITLE_Y = 3;
    private static final int NAME_X = 8, NAME_Y = 21, NAME_W = 78, NAME_H = 18;
    private static final int BUTTON_SIZE = 18, BUTTON_U = 0, SPRITE_V = 48;
    private static final int RESET_X = 169, RESET_ICON_U = 18, RESET_ICON_W = 10, RESET_ICON_H = 10;
    private static final int APPLY_X = 192, APPLY_ICON_U = 28, APPLY_ICON_W = 12, APPLY_ICON_H = 9;
    private static final int BUTTON_Y = 21;

    public ActivationLinkScreen(ActivationLinkMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        setWindowSize(WIDTH, HEIGHT + 4 + 108);
        super.init();
        addRenderableWidget(new IconButton(leftPos + RESET_X, topPos + BUTTON_Y, RESET_ICON_U, RESET_ICON_W, RESET_ICON_H,
            "reset", () -> {
                menu.clearContents();
                menu.sendClearPacket();
            }));
        addRenderableWidget(new IconButton(leftPos + APPLY_X, topPos + BUTTON_Y, APPLY_ICON_U, APPLY_ICON_W, APPLY_ICON_H,
            "apply", () -> {
                PacketDistributor.sendToServer(ActivationLinkApplyPacket.INSTANCE);
                onClose();
            }));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        renderPlayerInventory(graphics, leftPos + (WIDTH - 176) / 2, topPos + HEIGHT + 4);
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, WIDTH, HEIGHT);
        graphics.drawString(font, title, leftPos + (WIDTH - font.width(title)) / 2, topPos + TITLE_Y, 0xFFFFFF, true);
        renderBlockName(graphics);
    }

    private void renderBlockName(GuiGraphics graphics) {
        if (menu.contentHolder == null) return;
        Component name = menu.contentHolder.getBlockState().getBlock().getName();
        float scale = Math.min(1f, (NAME_W - 8f) / font.width(name));
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos + NAME_X + NAME_W / 2f, topPos + NAME_Y + (NAME_H - 8 * scale) / 2f + 0.5f, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, name, -font.width(name) / 2, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    private static MutableComponent text(String key) {
        return Component.translatable(KEY + key);
    }

    private static MutableComponent header(MutableComponent text) {
        return text.withStyle(s -> s.withColor(AbstractSimiWidget.HEADER_RGB.getRGB()));
    }

    private class IconButton extends AbstractSimiWidget {
        private final int iconU, iconW, iconH;
        private final Runnable action;

        IconButton(int x, int y, int iconU, int iconW, int iconH, String key, Runnable action) {
            super(x, y, BUTTON_SIZE, BUTTON_SIZE);
            this.iconU = iconU;
            this.iconW = iconW;
            this.iconH = iconH;
            this.action = action;
            toolTip.add(header(text(key)));
            toolTip.add(text(key + ".description").withStyle(ChatFormatting.GRAY));
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            action.run();
        }

        @Override
        protected void doRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            graphics.blit(TEXTURE, getX(), getY(), BUTTON_U, SPRITE_V, BUTTON_SIZE, BUTTON_SIZE);
            graphics.blit(TEXTURE, getX() + (BUTTON_SIZE - iconW + 1) / 2, getY() + 4, iconU, SPRITE_V, iconW, iconH);
            if (isHovered)
                graphics.fill(getX() + 1, getY() + 1, getX() + BUTTON_SIZE - 1, getY() + BUTTON_SIZE - 1, 0x30FFFFFF);
        }
    }
}
