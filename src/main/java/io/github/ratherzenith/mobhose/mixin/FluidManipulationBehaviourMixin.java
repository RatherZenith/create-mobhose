package io.github.ratherzenith.mobhose.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.simibubi.create.content.fluids.transfer.FluidManipulationBehaviour;

import io.github.ratherzenith.mobhose.duck.ManipulationAccess;
import net.minecraft.core.BlockPos;

/**
 * Exposes the fields Create's hose pulley logic uses to mark a fluid body as bottomless.
 */
@Mixin(value = FluidManipulationBehaviour.class, remap = false)
public abstract class FluidManipulationBehaviourMixin implements ManipulationAccess {

    @Shadow
    boolean infinite;

    @Shadow
    BlockPos rootPos;

    @Shadow
    List<FluidManipulationBehaviour.BlockPosEntry> frontier;

    @Shadow
    protected boolean counterpartActed;

    @Override
    public boolean mobhose$isInfinite() {
        return infinite;
    }

    @Override
    public void mobhose$setInfinite(boolean value) {
        this.infinite = value;
    }

    @Override
    public BlockPos mobhose$getRootPos() {
        return rootPos;
    }

    @Override
    public void mobhose$setRootPos(BlockPos pos) {
        this.rootPos = pos;
    }

    @Override
    public boolean mobhose$isSearchClean() {
        return frontier.isEmpty() && !counterpartActed;
    }

    @Override
    public void mobhose$clearCounterpartActed() {
        this.counterpartActed = false;
    }
}
