package dev.propulsionteam.propulsionsimulated.assemblerstick.item;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreatePropulsion.ID);

    public static final DeferredHolder<Item, CreativeToolItem> CREATIVE_TOOL = ITEMS.register("creative_tool",
            () -> new CreativeToolItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, AutoGlueItem> AUTO_GLUE = ITEMS.register("auto_glue",
            () -> new AutoGlueItem(new Item.Properties().stacksTo(1)));

    static {
        for (final String legacy : List.of("assembler_stick", "glued_contraption_mover", "glued_contraption_cloner", "contraption_remover")) {
            ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, legacy), CREATIVE_TOOL.getId());
        }
    }

    private ModItems() {
    }

    public static void register(final IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
