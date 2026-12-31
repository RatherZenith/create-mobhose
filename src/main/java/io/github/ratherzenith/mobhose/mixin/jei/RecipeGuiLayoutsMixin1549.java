package io.github.ratherzenith.mobhose.mixin.jei;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.recipes.IRecipeLayoutWithButtons;

/**
 * Pins the recipe layout to the top of JEI's recipe area (JEI 15.49 - 15.7x layout code).
 * Normally JEI vertically centres a single recipe, so the top of the page would move up and
 * down with the page height. With the top pinned, the page always starts at the same distance
 * from the top of the JEI window, no matter how tall the scene is.
 */
@Mixin(targets = "mezz.jei.gui.recipes.RecipeGuiLayouts")
public class RecipeGuiLayoutsMixin1549 {

    @Redirect(
        method = "updateLayout(Lmezz/jei/common/util/ImmutableRect2i;I)V",
        at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/IRecipeLayoutWithButtons;updateBounds(II)V"),
        require = 0,
        remap = false)
    private void mobhose$pinTop(IRecipeLayoutWithButtons<?> layout, int x, int y,
                                ImmutableRect2i recipeLayoutsArea, int recipesPerPage) {
        layout.updateBounds(x, recipeLayoutsArea.getY());
    }
}
