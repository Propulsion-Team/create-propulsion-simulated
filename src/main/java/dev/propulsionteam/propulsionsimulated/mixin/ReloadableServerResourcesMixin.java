package dev.propulsionteam.propulsionsimulated.mixin;

import dev.propulsionteam.propulsionsimulated.registries.PropulsionItemToggles;

import net.minecraft.core.HolderLookup;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

// Drops recipes whose result is an item disabled in the "items" section of the common config.
// Runs after tags are bound: resolving results earlier makes tag-output recipes (e.g. Immersive
// Engineering) cache empty results.

@Mixin(ReloadableServerResources.class)
public abstract class ReloadableServerResourcesMixin {
    @Shadow
    public abstract RecipeManager getRecipeManager();

    @Shadow
    public abstract HolderLookup.Provider getRegistryLookup();

    @Inject(method = "updateRegistryTags()V", at = @At("TAIL"))
    private void createpropulsion$removeDisabledItemRecipes(CallbackInfo ci) {
        RecipeManager recipeManager = getRecipeManager();
        List<RecipeHolder<?>> kept = PropulsionItemToggles.filterRecipes(recipeManager.getRecipes(), getRegistryLookup());
        if (kept != null) {
            recipeManager.replaceRecipes(kept);
        }
    }
}
