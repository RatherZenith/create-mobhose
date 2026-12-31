package io.github.ratherzenith.mobhose.compat.jei;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.compat.jei.category.animations.AnimatedKinetics;
import com.simibubi.create.content.fluids.hosePulley.HosePulleyBlock;

import io.github.ratherzenith.mobhose.MobHose;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;

import net.createmod.catnip.gui.UIRenderHelper;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * JEI recipe page for {@code mobhose:mobhose} ("Mob Extraction" / "生物抽取").
 *
 * <p>Each page shows a red Seat with a Hose Pulley two blocks above it, the hose hanging down and
 * the mob sitting on the seat. The extracted fluid is displayed in a regular 16x16 fluid slot next
 * to the pulley. The mob is drawn with the vanilla entity renderer, so it looks exactly like in
 * world; when the rule requires it, the preview mob is named "Dinnerbone" and therefore flipped
 * upside down by the vanilla renderer.
 */
public class MobExtractionCategory extends AbstractRecipeCategory<MobExtractionRecipe> {

    public static final RecipeType<MobExtractionRecipe> RECIPE_TYPE =
        RecipeType.create(MobHose.MOD_ID, "mobhose", MobExtractionRecipe.class);

    private static final int WIDTH = 96;
    private static final int HEIGHT = 72;

    /** Screen position of the scene origin (bottom of the hose pulley block). */
    private static final float SCENE_X = 22.0f;
    private static final float SCENE_Y = 26.0f;
    /** Pixels per block. */
    private static final float SCENE_SCALE = 22.0f;

    /**
     * Offsets relative to the hose pulley in GuiGameElement's local space. That space is already
     * flipped for GUI rendering, so positive Y moves a block DOWN the scene.
     */
    private static final int HOSE_Y = 1;
    private static final int SEAT_Y = 2;
    /** Entity anchor on top of the 8px-high seat cushion (1.5 blocks below the pulley origin). */
    private static final float SEAT_TOP_Y = 1.5f;

    private static final int FLUID_SLOT_X = 74;
    private static final int FLUID_SLOT_Y = 10;

    /**
     * Y rotation of the Flywheel-only hose coil model. Mirrors Create's world rendering:
     * {@code AbstractPulleyVisual} turns {@code HOSE_COIL} by
     * {@code AngleHelper.horizontalAngle(Direction.get(POSITIVE, block.getRotationAxis(state)))},
     * which is {@code horizontalAngle(EAST) = 90} for the X shaft axis of a south-facing pulley.
     */
    private static final float COIL_Y_ROTATION = 90.0f;
    /** Vanilla mob preview yaw (degrees), turned towards the isometric camera. */
    private static final float MOB_YAW = 45.0f;
    private static final String DINNERBONE_NAME = "Dinnerbone";

    @Nullable
    private ClientLevel cachedLevel;
    private final Map<MobExtractionRecipe, Entity> entityCache = new HashMap<>();
    private final Set<MobExtractionRecipe> failedEntities = new HashSet<>();

    public MobExtractionCategory(IGuiHelper guiHelper) {
        super(
            RECIPE_TYPE,
            Component.translatable("mobhose.recipe.mob_extraction"),
            guiHelper.createDrawableItemStack(new ItemStack(AllBlocks.HOSE_PULLEY.get())),
            WIDTH,
            HEIGHT
        );
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MobExtractionRecipe recipe, IFocusGroup focuses) {
        // The fluid is the recipe output; regular 16x16 fluid slot rendered by JEI's fluid renderer.
        builder.addOutputSlot(FLUID_SLOT_X, FLUID_SLOT_Y)
            .setFluidRenderer(1000, false, 16, 16)
            .setStandardSlotBackground()
            .addFluidStack(recipe.fluid(), 1000);

        // Link the bucket form as well, without showing a second slot: looking up the bucket (R)
        // finds this recipe just like looking up the fluid itself.
        Item bucket = recipe.fluid().getBucket();
        if (bucket != null && bucket != Items.AIR) {
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                .addItemStack(new ItemStack(bucket));
        }
    }

    @Override
    public void draw(MobExtractionRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(SCENE_X, SCENE_Y, 100.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(-15.5f));
        poseStack.mulPose(Axis.YP.rotationDegrees(22.5f));

        // Hose Pulley (top), extended hose with its magnet tip (middle), red Seat (bottom).
        // Create renders the pulley's coil, rope and magnet with Flywheel in world, so they are
        // partial models here too instead of coming from the block model / block entity renderer.
        BlockState pulleyState = AllBlocks.HOSE_PULLEY.getDefaultState()
            .setValue(HosePulleyBlock.HORIZONTAL_FACING, Direction.SOUTH);
        GuiGameElement.of(pulleyState)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllPartialModels.HOSE_COIL)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .rotateBlock(0, COIL_Y_ROTATION, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllPartialModels.HOSE_MAGNET)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .atLocal(0, HOSE_Y, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllBlocks.SEATS.get(DyeColor.RED).getDefaultState())
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .atLocal(0, SEAT_Y, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);

        renderMob(recipe, guiGraphics, poseStack);
        poseStack.popPose();
    }

    private void renderMob(MobExtractionRecipe recipe, GuiGraphics guiGraphics, PoseStack poseStack) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return;

        Entity entity = getOrCreateEntity(recipe, level);
        if (entity == null)
            return;

        poseStack.pushPose();
        poseStack.scale(SCENE_SCALE, SCENE_SCALE, SCENE_SCALE);
        poseStack.translate(0.5f, SEAT_TOP_Y, 0.5f);
        UIRenderHelper.flipForGuiRender(poseStack);

        // Vanilla entity renderer; use the same GUI 3D lighting as the blocks around it so the
        // mob matches the scene lighting.
        Lighting.setupFor3DItems();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0f, 1.0f, poseStack,
            guiGraphics.bufferSource(), LightTexture.FULL_BRIGHT));
        guiGraphics.flush();
        dispatcher.setRenderShadow(true);

        poseStack.popPose();
    }

    @Nullable
    private Entity getOrCreateEntity(MobExtractionRecipe recipe, ClientLevel level) {
        if (cachedLevel != level) {
            cachedLevel = level;
            entityCache.clear();
            failedEntities.clear();
        }
        if (failedEntities.contains(recipe))
            return null;
        Entity cached = entityCache.get(recipe);
        if (cached != null) {
            cached.tickCount = (int) (level.getGameTime() % 1048576L);
            return cached;
        }

        Entity entity = recipe.entityType().create(level);
        if (entity == null) {
            failedEntities.add(recipe);
            return null;
        }
        if (recipe.dinnerbone())
            entity.setCustomName(Component.literal(DINNERBONE_NAME));
        entity.setYRot(MOB_YAW);
        entity.setXRot(0.0f);
        entity.yRotO = MOB_YAW;
        entity.xRotO = 0.0f;
        if (entity instanceof LivingEntity living) {
            living.yBodyRot = MOB_YAW;
            living.yBodyRotO = MOB_YAW;
            living.yHeadRot = MOB_YAW;
            living.yHeadRotO = MOB_YAW;
        }
        entity.tickCount = (int) (level.getGameTime() % 1048576L);

        entityCache.put(recipe, entity);
        return entity;
    }
}
