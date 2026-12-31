package io.github.ratherzenith.mobhose.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;

import io.github.ratherzenith.mobhose.MobHose;
import io.github.ratherzenith.mobhose.config.MobHoseConfig;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Client side JEI integration. Only loaded by JEI (which is client only), so the dedicated server
 * never touches any of the client classes in this package.
 */
@JeiPlugin
public class MobHoseJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = new ResourceLocation(MobHose.MOD_ID, "jei");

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
        List<MobExtractionRecipe> recipes = new ArrayList<>();
        for (MobHoseConfig.Rule rule : MobHoseConfig.rules()) {
            EntityType<?> entityType = ForgeRegistries.ENTITY_TYPES.getValue(rule.mob());
            if (entityType == null)
                continue;
            recipes.add(new MobExtractionRecipe(rule.mob(), entityType, rule.fluid(), rule.dinnerbone()));
        }
        registration.addRecipes(MobExtractionCategory.RECIPE_TYPE, recipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(AllBlocks.HOSE_PULLEY.get()), MobExtractionCategory.RECIPE_TYPE);
    }
}
