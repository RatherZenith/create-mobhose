package io.github.ratherzenith.mobhose.duck;

import net.minecraft.world.level.material.Fluid;

/**
 * Duck interface injected into {@code FluidDrainingBehaviour} by our mixin.
 * Exposes the fluid the drainer is currently extracting.
 */
public interface DrainingAccess {

    Fluid mobhose$getFluid();

    void mobhose$setFluid(Fluid fluid);

    /** True when the drainer has no queued blocks or pending validation work. */
    boolean mobhose$isWorkQueueClean();
}
