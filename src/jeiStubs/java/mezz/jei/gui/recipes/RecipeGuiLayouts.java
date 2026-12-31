package mezz.jei.gui.recipes;

import mezz.jei.common.util.ImmutableRect2i;

/**
 * Compile-time stub for JEI's internal recipe layouts helper. Never shipped. Declares both
 * known {@code updateLayout} signatures (JEI 15.49 and JEI 15.75) so the version specific
 * mixins can target them.
 */
public class RecipeGuiLayouts {
    public void updateLayout(ImmutableRect2i recipeLayoutsArea, int recipesPerPage) {
    }

    public void updateLayout(ImmutableRect2i recipeLayoutsArea, RecipeGuiGrid grid, RecipeGuiScrollState scrollState) {
    }
}
