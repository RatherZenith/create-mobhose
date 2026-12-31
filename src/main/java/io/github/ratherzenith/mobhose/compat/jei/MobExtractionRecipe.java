package io.github.ratherzenith.mobhose.compat.jei;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.material.Fluid;

/**
 * One entry of the JEI {@code mobhose:mobhose} recipe type: a mob and the fluid that can be
 * extracted from it.
 *
 * @param mobId      registry id of the mob, e.g. {@code minecraft:cow}
 * @param entityType resolved entity type, used by the category to render the mob
 * @param fluid      fluid that the hose pulley extracts infinitely
 * @param dinnerbone whether the mob has to be named "Dinnerbone" (or "Grumm"); the JEI preview
 *                   then names the mob "Dinnerbone" so the vanilla renderer flips it upside down
 */
public record MobExtractionRecipe(ResourceLocation mobId, EntityType<?> entityType, Fluid fluid, boolean dinnerbone) {}
