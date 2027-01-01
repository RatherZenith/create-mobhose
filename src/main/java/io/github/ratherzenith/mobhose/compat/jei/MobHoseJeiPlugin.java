package io.github.ratherzenith.mobhose.compat.jei;

import java.util.List;

import com.simibubi.create.AllBlocks;

import io.github.ratherzenith.mobhose.MobHose;
import io.github.ratherzenith.mobhose.client.ClientRuleSync;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Client side JEI integration. Only loaded by JEI (which is client only), so the dedicated server
 * never touches any of the client classes in this package.
 *
 * <p>Recipes are not read from any local config: the plugin starts with an empty recipe list and
 * {@link ClientRuleSync} feeds it the rules synced from the server (on join and whenever the
 * server's config changes) through {@link JeiRecipeApplier}.
 */
@JeiPlugin
public class MobHoseJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = new ResourceLocation(MobHose.MOD_ID, "jei");

    private JeiRecipeApplier applier;

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MobExtractionCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        // Server-authoritative: nothing is registered from the client's local mobhose.tmol.
        registration.addRecipes(MobExtractionCategory.RECIPE_TYPE, List.of());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(AllBlocks.HOSE_PULLEY.get()), MobExtractionCategory.RECIPE_TYPE);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        JeiRecipeApplier newApplier = new JeiRecipeApplier(jeiRuntime);
        applier = newApplier;
        ClientRuleSync.setApplier(newApplier);
    }

    @Override
    public void onRuntimeUnavailable() {
        if (applier != null) {
            ClientRuleSync.clearApplier(applier);
            applier = null;
        }
    }
}
