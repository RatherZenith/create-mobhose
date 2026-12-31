package io.github.ratherzenith.mobhose.compat.jei;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.joml.Vector3f;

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
import mezz.jei.api.recipe.category.IRecipeCategory;

import net.createmod.catnip.gui.UIRenderHelper;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * JEI recipe page for {@code mobhose:mobhose} ("Mob Extraction" / "生物抽取").
 *
 * <p>Each page shows a red Seat with a Hose Pulley above it, the hose reaching down and the mob
 * sitting on the seat. The distance between the seat and the pulley grows with the mob's bounding
 * box height ({@code ceil(height + 0.5) + 1} blocks above the seat), so the whole pulley stays
 * visible even for big mobs such as a Ghast. The extracted fluid is displayed in a 16x16 fluid
 * slot next to the pulley. The mob is drawn with the vanilla entity renderer, so it looks exactly
 * like in world; when the rule requires it, the preview mob is named "Dinnerbone" and therefore
 * flipped upside down by the vanilla renderer. Its gaze follows the mouse pointer.
 *
 * <p>The page height is different for every recipe (it depends on the mob's height), so this class
 * implements {@link IRecipeCategory} directly instead of using {@code AbstractRecipeCategory}.
 */
public class MobExtractionCategory implements IRecipeCategory<MobExtractionRecipe> {

    public static final RecipeType<MobExtractionRecipe> RECIPE_TYPE =
        RecipeType.create(MobHose.MOD_ID, "mobhose", MobExtractionRecipe.class);

    private static final int WIDTH = 96;
    /** Height reported before any recipe layout has been requested. */
    private static final int DEFAULT_HEIGHT = 84;

    /** Screen position of the scene origin (bottom of the hose pulley block). */
    private static final float SCENE_X = 22.0f;
    private static final float SCENE_Y = 29.5f;
    /** Pixels per block. */
    private static final float SCENE_SCALE = 22.0f;
    /** Isometric camera rotation, applied as Rx(-15.5) then Ry(22.5). */
    private static final float SCENE_ROT_X = -15.5f;
    private static final float SCENE_ROT_Y = 22.5f;

    /** First hose block below the pulley in GuiGameElement's flipped space (positive Y is DOWN). */
    private static final int HOSE_START_Y = 1;
    private static final float BOTTOM_MARGIN = 6.0f;

    private static final int FLUID_SLOT_X = 70;
    private static final int FLUID_SLOT_Y = 10;

    /**
     * Y rotation of the Flywheel-only hose coil model. Mirrors Create's world rendering:
     * {@code AbstractPulleyVisual} turns {@code HOSE_COIL} by
     * {@code AngleHelper.horizontalAngle(Direction.get(POSITIVE, block.getRotationAxis(state)))},
     * which is {@code horizontalAngle(EAST) = 90} for the X shaft axis of a south-facing pulley.
     */
    private static final float COIL_Y_ROTATION = 90.0f;
    /** Mob preview yaw (degrees) that faces the isometric camera when the mouse pointer is on the mob. */
    private static final float BASE_MOB_YAW = 45.0f;
    /** Limits for the mouse-following gaze, relative to the base pose. */
    private static final float MAX_LOOK_YAW_OFFSET = 80.0f;
    private static final float MAX_LOOK_PITCH = 45.0f;
    /** The body only follows half of the look yaw while the head turns all the way (like the player preview). */
    private static final float BODY_TURN_FACTOR = 0.5f;
    private static final String DINNERBONE_NAME = "Dinnerbone";

    private static final double COS_SCENE_Y = Math.cos(Math.toRadians(SCENE_ROT_Y));
    private static final double SIN_SCENE_Y = Math.sin(Math.toRadians(SCENE_ROT_Y));
    private static final double COS_SCENE_X = Math.cos(Math.toRadians(SCENE_ROT_X));
    private static final double SIN_SCENE_X = Math.sin(Math.toRadians(SCENE_ROT_X));

    private final Component title;
    private final IDrawable icon;

    /**
     * Size of the recipe layout for the recipe passed to {@link #setRecipe} last. JEI asks for the
     * category size right after setRecipe when it builds a recipe layout, so every recipe gets a
     * page tall enough for its own mob. Each built layout keeps its own copy of the size.
     */
    private volatile int layoutWidth = WIDTH;
    private volatile int layoutHeight = DEFAULT_HEIGHT;

    @Nullable
    private ClientLevel cachedLevel;
    private final Map<MobExtractionRecipe, Entity> entityCache = new HashMap<>();
    private final Set<MobExtractionRecipe> failedEntities = new HashSet<>();

    public MobExtractionCategory(IGuiHelper guiHelper) {
        this.title = Component.translatable("mobhose.recipe.mob_extraction");
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(AllBlocks.HOSE_PULLEY.get()));
    }

    @Override
    public RecipeType<MobExtractionRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return layoutWidth;
    }

    @Override
    public int getHeight() {
        return layoutHeight;
    }

    /** Number of blocks between the seat block and the hose pulley: {@code ceil(height + 0.5) + 1}. */
    private static int seatDistance(float entityHeight) {
        return Mth.ceil(entityHeight + 0.5f) + 1;
    }

    /**
     * Page height for a mob standing at {@code seatDistance} blocks below the pulley. The pulley
     * stays at a fixed spot near the top; only the lower part of the scene grows with the mob.
     */
    private static int layoutHeight(int seatDistance) {
        // Lowest screen point of the scene: bottom of the seat block, with the front corner (x=0, z=1)
        // of the block footprint giving the maximum projected Z term.
        double seatBottomY = COS_SCENE_X * seatDistance - SIN_SCENE_X * COS_SCENE_Y;
        return Mth.ceil(SCENE_Y + SCENE_SCALE * seatBottomY + BOTTOM_MARGIN);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MobExtractionRecipe recipe, IFocusGroup focuses) {
        int seatDistance = seatDistance(recipe.entityType().getHeight());
        this.layoutWidth = WIDTH;
        this.layoutHeight = layoutHeight(seatDistance);

        // The fluid is the recipe output; regular 16x16 fluid slot rendered by JEI's fluid renderer,
        // with no slot background box.
        builder.addOutputSlot(FLUID_SLOT_X, FLUID_SLOT_Y)
            .setFluidRenderer(1000, false, 16, 16)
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
        int seatDistance = seatDistance(recipe.entityType().getHeight());

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(SCENE_X, SCENE_Y, 100.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(SCENE_ROT_X));
        poseStack.mulPose(Axis.YP.rotationDegrees(SCENE_ROT_Y));

        // Hose Pulley with the Flywheel-only parts of its kinetic visual (shaft and coil), the
        // extended hose reaching down to the seat, and the red Seat.
        BlockState pulleyState = AllBlocks.HOSE_PULLEY.getDefaultState()
            .setValue(HosePulleyBlock.HORIZONTAL_FACING, Direction.SOUTH);
        GuiGameElement.of(pulleyState)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X))
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllPartialModels.HOSE_COIL)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .rotateBlock(0, COIL_Y_ROTATION, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        // Rope blocks filling the gap, then the magnet tip in the block right above the seat.
        for (int y = HOSE_START_Y; y <= seatDistance - 2; y++) {
            GuiGameElement.of(AllPartialModels.HOSE)
                .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
                .atLocal(0, y, 0)
                .scale(SCENE_SCALE)
                .render(guiGraphics);
        }
        GuiGameElement.of(AllPartialModels.HOSE_MAGNET)
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .atLocal(0, seatDistance - 1, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);
        GuiGameElement.of(AllBlocks.SEATS.get(DyeColor.RED).getDefaultState())
            .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
            .atLocal(0, seatDistance, 0)
            .scale(SCENE_SCALE)
            .render(guiGraphics);

        renderMob(recipe, guiGraphics, poseStack, seatDistance, mouseX, mouseY);
        poseStack.popPose();
    }

    private void renderMob(MobExtractionRecipe recipe, GuiGraphics guiGraphics, PoseStack poseStack,
                           int seatDistance, double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return;

        Entity entity = getOrCreateEntity(recipe, level);
        if (entity == null)
            return;

        applyMouseLook(entity, recipe, seatDistance, mouseX, mouseY);

        poseStack.pushPose();
        poseStack.scale(SCENE_SCALE, SCENE_SCALE, SCENE_SCALE);
        // Standing on the seat cushion: the 8px-high cushion top is 0.5 block above the seat block bottom.
        poseStack.translate(0.5f, seatDistance - 0.5f, 0.5f);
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

    /**
     * Turns the preview mob so that its face points at the mouse pointer. The pointer offset is
     * converted from recipe GUI space back through the isometric scene rotation into entity-local
     * (Y up) space; yaw and pitch then come straight from the resulting direction vector.
     */
    private static void applyMouseLook(Entity entity, MobExtractionRecipe recipe, int seatDistance,
                                       double mouseX, double mouseY) {
        float headHeight = Math.max(0.2f, entity.getBbHeight() * 0.85f);
        double[] head = projectLocal(0.5, seatDistance - 0.5f - headHeight, 0.5);
        double dx = mouseX - head[0];
        double dy = mouseY - head[1];

        float targetYaw;
        float pitch;
        double lengthSq = dx * dx + dy * dy;
        if (lengthSq < 9.0) {
            // Pointer right on the mob: look straight at the player.
            targetYaw = BASE_MOB_YAW;
            pitch = 0.0f;
        } else {
            double length = Math.sqrt(lengthSq);
            Vector3f dir = new Vector3f((float) (dx / length), (float) (dy / length), 0.0f);
            // Undo the scene rotation (Rx * Ry)^-1 = Ry(-22.5) * Rx(15.5).
            dir.rotateX((float) Math.toRadians(-SCENE_ROT_X));
            dir.rotateY((float) Math.toRadians(-SCENE_ROT_Y));
            // Undo the GUI Y flip to get entity-local coordinates with Y pointing up.
            dir.y = -dir.y;
            dir.normalize();

            targetYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            pitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(dir.y, -1.0f, 1.0f)));
            float yawOffset = Mth.clamp(Mth.wrapDegrees(targetYaw - BASE_MOB_YAW), -MAX_LOOK_YAW_OFFSET, MAX_LOOK_YAW_OFFSET);
            targetYaw = BASE_MOB_YAW + yawOffset;
            pitch = Mth.clamp(pitch, -MAX_LOOK_PITCH, MAX_LOOK_PITCH);
        }

        float bodyYaw = BASE_MOB_YAW + (targetYaw - BASE_MOB_YAW) * BODY_TURN_FACTOR;
        // The whole model of a "Dinnerbone" mob is flipped upside down, which mirrors the head's
        // local yaw and pitch, so those two values are compensated for flipped previews.
        boolean flipped = recipe.dinnerbone();
        float modelPitch = flipped ? -pitch : pitch;

        entity.setYRot(targetYaw);
        entity.setXRot(modelPitch);
        entity.yRotO = targetYaw;
        entity.xRotO = modelPitch;
        if (entity instanceof LivingEntity living) {
            living.yBodyRot = bodyYaw;
            living.yBodyRotO = bodyYaw;
            living.yHeadRot = flipped ? 2.0f * bodyYaw - targetYaw : targetYaw;
            living.yHeadRotO = living.yHeadRot;
        }
    }

    /**
     * Projects a point given in the scene's flipped local block space (relative to the pulley
     * origin, positive Y is down) into recipe GUI coordinates.
     */
    private static double[] projectLocal(double x, double y, double z) {
        double x1 = COS_SCENE_Y * x + SIN_SCENE_Y * z;
        double z1 = -SIN_SCENE_Y * x + COS_SCENE_Y * z;
        double y2 = COS_SCENE_X * y - SIN_SCENE_X * z1;
        return new double[] {SCENE_X + SCENE_SCALE * x1, SCENE_Y + SCENE_SCALE * y2};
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
        entity.setYRot(BASE_MOB_YAW);
        entity.setXRot(0.0f);
        entity.yRotO = BASE_MOB_YAW;
        entity.xRotO = 0.0f;
        if (entity instanceof LivingEntity living) {
            living.yBodyRot = BASE_MOB_YAW;
            living.yBodyRotO = BASE_MOB_YAW;
            living.yHeadRot = BASE_MOB_YAW;
            living.yHeadRotO = BASE_MOB_YAW;
        }
        entity.tickCount = (int) (level.getGameTime() % 1048576L);

        entityCache.put(recipe, entity);
        return entity;
    }
}
