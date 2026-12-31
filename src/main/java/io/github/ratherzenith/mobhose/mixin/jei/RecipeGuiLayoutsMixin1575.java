package io.github.ratherzenith.mobhose.mixin.jei;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.recipes.IRecipeLayoutWithButtons;
import mezz.jei.gui.recipes.RecipeGuiGrid;
import mezz.jei.gui.recipes.RecipeGuiScrollState;

/**
 * Pins the recipe layout to the top of JEI's recipe area (JEI 15.75+ grid based layout code).
 * Paged mode keeps the page top at a fixed distance from the top of the JEI window; scrolling
 * mode is left untouched so its scrolling still works.
 */
@Mixin(targets = "mezz.jei.gui.recipes.RecipeGuiLayouts")
public class RecipeGuiLayoutsMixin1575 {

    @Redirect(
        method = "updateLayout(Lmezz/jei/common/util/ImmutableRect2i;Lmezz/jei/gui/recipes/RecipeGuiGrid;Lmezz/jei/gui/recipes/RecipeGuiScrollState;)V",
        at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/IRecipeLayoutWithButtons;updateBounds(II)V"),
        require = 0,
        remap = false)
    private void mobhose$pinTop(IRecipeLayoutWithButtons<?> layout, int x, int y,
                                ImmutableRect2i recipeLayoutsArea, RecipeGuiGrid grid,
                                RecipeGuiScrollState scrollState) {
        layout.updateBounds(x, scrollState == null ? recipeLayoutsArea.getY() : y);
    }
}
