package io.github.ratherzenith.mobhose.duck;

import net.minecraft.core.BlockPos;

/**
 * Duck interface injected into {@code FluidManipulationBehaviour} by our mixin.
 * Exposes the state Create itself uses for "infinite" fluid sources.
 */
public interface ManipulationAccess {

    boolean mobhose$isInfinite();

    void mobhose$setInfinite(boolean value);

    BlockPos mobhose$getRootPos();

    void mobhose$setRootPos(BlockPos pos);

    /** True when no search/validation travel is in progress and no counterpart flag is pending. */
    boolean mobhose$isSearchClean();

    void mobhose$clearCounterpartActed();
}
