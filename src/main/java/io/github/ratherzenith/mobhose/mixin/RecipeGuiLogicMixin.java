package io.github.ratherzenith.mobhose.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Client-side JEI hook: mob extraction recipes have a dynamic height, so JEI's own pagination
 * could mix recipes of different heights on one page (and then push the tall one out of the
 * window). Force exactly one recipe per page for this category. Applied only when JEI is
 * installed; does nothing for any other category.
 */
@Mixin(targets = "mezz.jei.gui.recipes.RecipeGuiLogic")
public class RecipeGuiLogicMixin {

    @ModifyArg(
        method = "getVisibleRecipeLayoutsWithButtons",
        at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/lookups/ILookupState;setRecipesPerPage(I)V"),
        index = 0,
        require = 0,
        remap = false)
    private int mobhose$oneRecipePerPage(int recipesPerPage) {
        return 1;
    }
}
