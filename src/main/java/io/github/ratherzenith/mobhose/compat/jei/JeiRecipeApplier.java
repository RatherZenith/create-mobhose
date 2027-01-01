package io.github.ratherzenith.mobhose.compat.jei;

import java.util.ArrayList;
import java.util.List;

import io.github.ratherzenith.mobhose.client.ClientRuleSync;

import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.runtime.IJeiRuntime;

/**
 * Mirrors the server-synced recipe list into JEI's live recipe manager so recipes can change while
 * the game is running (joining a server, {@code /mobhose} commands, hot reload, reconnect).
 *
 * <p>JEI tracks hidden recipes by object identity, so the exact recipe instances that were added
 * are remembered and reused when a rule disappears and later comes back.
 */
final class JeiRecipeApplier implements ClientRuleSync.RecipeApplier {

    private final IRecipeManager recipeManager;
    /** Recipes handed to JEI at least once during this runtime's lifetime. */
    private final List<MobExtractionRecipe> known = new ArrayList<>();
    /** Recipes that are currently visible. */
    private final List<MobExtractionRecipe> visible = new ArrayList<>();

    JeiRecipeApplier(IJeiRuntime runtime) {
        this.recipeManager = runtime.getRecipeManager();
    }

    @Override
    public void apply(List<MobExtractionRecipe> desired) {
        // Reuse the instances JEI already knows about for rules that are still present.
        List<MobExtractionRecipe> target = new ArrayList<>(desired.size());
        for (MobExtractionRecipe wanted : desired) {
            MobExtractionRecipe existing = findEqual(known, wanted);
            target.add(existing != null ? existing : wanted);
        }

        // Hide recipes that are no longer wanted.
        for (MobExtractionRecipe shown : new ArrayList<>(visible)) {
            if (!target.contains(shown)) {
                recipeManager.hideRecipes(MobExtractionCategory.RECIPE_TYPE, List.of(shown));
                visible.remove(shown);
            }
        }

        // Add new recipes, or unhide previously hidden ones.
        for (MobExtractionRecipe recipe : target) {
            if (visible.contains(recipe))
                continue;
            if (known.contains(recipe)) {
                recipeManager.unhideRecipes(MobExtractionCategory.RECIPE_TYPE, List.of(recipe));
            } else {
                recipeManager.addRecipes(MobExtractionCategory.RECIPE_TYPE, List.of(recipe));
                known.add(recipe);
            }
            visible.add(recipe);
        }
    }

    private static MobExtractionRecipe findEqual(List<MobExtractionRecipe> recipes, MobExtractionRecipe wanted) {
        for (MobExtractionRecipe recipe : recipes) {
            if (recipe.equals(wanted))
                return recipe;
        }
        return null;
    }
}
