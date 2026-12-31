package mezz.jei.gui.recipes;

import java.util.List;

/**
 * Compile-time stub for JEI's internal recipe GUI logic. Never shipped. The method bodies only
 * mirror the call sites targeted by the mixin so the annotation processor can validate them.
 */
public class RecipeGuiLogic {
    private mezz.jei.gui.recipes.lookups.ILookupState state;

    public List<IRecipeLayoutWithButtons<?>> getVisibleRecipeLayoutsWithButtons(int availableHeight, int minRecipePadding, Object container) {
        this.state.setRecipesPerPage(1);
        return null;
    }

    public List<IRecipeLayoutWithButtons<?>> getVisibleRecipeLayoutsWithButtons(Object availableSize, Object container) {
        this.state.setRecipesPerPage(1);
        return null;
    }
}
