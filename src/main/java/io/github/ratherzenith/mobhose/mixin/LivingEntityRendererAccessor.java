package io.github.ratherzenith.mobhose.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Gives this addon access to the protected per-renderer model scale (for example the Ghast
 * renders its model 4.5 times larger than the raw model parts), so the JEI preview page can be
 * sized around the actual rendered model instead of just the hitbox.
 */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {

    @Invoker("scale")
    void mobhose$scale(LivingEntity entity, PoseStack poseStack, float partialTicks);
}
