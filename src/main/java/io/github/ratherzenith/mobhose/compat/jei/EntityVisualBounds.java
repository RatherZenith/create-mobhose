package io.github.ratherzenith.mobhose.compat.jei;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import io.github.ratherzenith.mobhose.mixin.LivingEntityRendererAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * Bounding box of the model a mob actually renders, in entity-local blocks (feet at y = 0, +y
 * up, x/z centred on the entity). Some mobs look much bigger than their hitbox (a Ghast's model
 * is 4.5 blocks wide and its tentacles hang several blocks below its feet), which is why the
 * JEI page cannot be sized from {@link EntityType#getWidth()} / {@link EntityType#getHeight()}
 * alone. Falls back to the hitbox if the model bounds cannot be measured.
 */
public final class EntityVisualBounds {

    public final float minX;
    public final float minY;
    public final float minZ;
    public final float maxX;
    public final float maxY;
    public final float maxZ;

    private EntityVisualBounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    private static EntityVisualBounds hitbox(EntityType<?> type) {
        float half = Math.max(0.05f, type.getWidth() * 0.5f);
        float height = Math.max(0.05f, type.getHeight());
        return new EntityVisualBounds(-half, 0.0f, -half, half, height, half);
    }

    public static EntityVisualBounds of(EntityType<?> type, Level level) {
        EntityVisualBounds fallback = hitbox(type);
        if (level == null)
            return fallback;
        Entity entity;
        try {
            entity = type.create(level);
        } catch (Throwable t) {
            return fallback;
        }
        if (entity == null)
            return fallback;

        try {
            Minecraft minecraft = Minecraft.getInstance();
            EntityRenderer<?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer<?, ?> livingRenderer) || !(entity instanceof LivingEntity living))
                return fallback;

            EntityModel<?> model = livingRenderer.getModel();
            List<ModelPart> roots = rootParts(model);
            resetPose(roots);
            poseModelIdle(model, entity);
            // Same transform chain LivingEntityRenderer wraps around the model while rendering:
            // flip, renderer-specific scale (Ghast 4.5x, ...), then lift by 1.501 blocks.
            PoseStack pose = new PoseStack();
            pose.scale(-1.0f, -1.0f, 1.0f);
            ((LivingEntityRendererAccessor) (Object) livingRenderer).mobhose$scale(living, pose, 1.0f);
            pose.translate(0.0f, -1.501f, 0.0f);

            BoundsAccumulator accumulator = new BoundsAccumulator();
            for (ModelPart root : roots)
                accumulator.add(root, pose);
            return accumulator.bounds(fallback);
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static void resetPose(List<ModelPart> roots) {
        for (ModelPart root : roots) {
            try (Stream<ModelPart> stream = root.getAllParts()) {
                stream.forEach(ModelPart::resetPose);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void poseModelIdle(EntityModel<?> model, Entity entity) {
        try {
            EntityModel raw = model;
            raw.young = false;
            raw.setupAnim(entity, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        } catch (Throwable ignored) {
        }
    }

    private static List<ModelPart> rootParts(EntityModel<?> model) throws IllegalAccessException {
        if (model instanceof HierarchicalModel<?> hierarchical) {
            return List.of(hierarchical.root());
        }

        // Older style models (e.g. QuadrupedModel used by cows/pigs/sheep) hold their parts in
        // plain fields instead of a root part; collect every ModelPart field and visit only
        // the top-most ones, so child parts are not transformed twice.
        Set<ModelPart> found = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Class<?> c = model.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()))
                    continue;
                Class<?> type = field.getType();
                if (!ModelPart.class.isAssignableFrom(type) && !(type.isArray() && ModelPart.class.isAssignableFrom(type.getComponentType()))
                    && !Iterable.class.isAssignableFrom(type))
                    continue;
                try {
                    field.setAccessible(true);
                    collectParts(field.get(model), found);
                } catch (Throwable ignored) {
                }
            }
        }

        Set<ModelPart> descendants = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ModelPart part : found) {
            try (Stream<ModelPart> stream = part.getAllParts()) {
                stream.forEach(p -> {
                    if (p != part)
                        descendants.add(p);
                });
            }
        }
        List<ModelPart> roots = new ArrayList<>();
        for (ModelPart part : found) {
            if (!descendants.contains(part))
                roots.add(part);
        }
        return roots;
    }

    private static void collectParts(Object value, Set<ModelPart> out) {
        if (value instanceof ModelPart part) {
            out.add(part);
        } else if (value instanceof ModelPart[] array) {
            Collections.addAll(out, array);
        } else if (value instanceof Iterable<?> iterable) {
            for (Object element : iterable) {
                if (element instanceof ModelPart part)
                    out.add(part);
            }
        }
    }

    private static final class BoundsAccumulator {
        private float minX = Float.POSITIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float minZ = Float.POSITIVE_INFINITY;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;

        void add(ModelPart part, PoseStack pose) {
            part.visit(pose, (partPose, path, index, cube) -> include(partPose.pose(), cube));
        }

        private void include(Matrix4f matrix, ModelPart.Cube cube) {
            // Cube bounds are in model pixels; vertices are rendered divided by 16.
            float[] xs = {cube.minX / 16.0f, cube.maxX / 16.0f};
            float[] ys = {cube.minY / 16.0f, cube.maxY / 16.0f};
            float[] zs = {cube.minZ / 16.0f, cube.maxZ / 16.0f};
            Vector3f v = new Vector3f();
            for (float x : xs) {
                for (float y : ys) {
                    for (float z : zs) {
                        v.set(x, y, z);
                        matrix.transformPosition(v);
                        minX = Math.min(minX, v.x);
                        minY = Math.min(minY, v.y);
                        minZ = Math.min(minZ, v.z);
                        maxX = Math.max(maxX, v.x);
                        maxY = Math.max(maxY, v.y);
                        maxZ = Math.max(maxZ, v.z);
                    }
                }
            }
        }

        EntityVisualBounds bounds(EntityVisualBounds fallback) {
            if (!(minX <= maxX) || !(minY <= maxY) || !(minZ <= maxZ) || Float.isInfinite(minX) || Float.isInfinite(maxY))
                return fallback;
            return new EntityVisualBounds(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
