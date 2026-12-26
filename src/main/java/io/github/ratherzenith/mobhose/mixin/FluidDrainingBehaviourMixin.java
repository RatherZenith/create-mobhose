package io.github.ratherzenith.mobhose.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.simibubi.create.content.fluids.transfer.FluidDrainingBehaviour;
import com.simibubi.create.content.fluids.transfer.FluidManipulationBehaviour;

import io.github.ratherzenith.mobhose.duck.DrainingAccess;
import it.unimi.dsi.fastutil.PriorityQueue;
import net.minecraft.world.level.material.Fluid;

/**
 * Exposes the fluid currently being drained by a {@link FluidDrainingBehaviour}.
 */
@Mixin(value = FluidDrainingBehaviour.class, remap = false)
public abstract class FluidDrainingBehaviourMixin implements DrainingAccess {

    @Shadow
    Fluid fluid;

    @Shadow
    PriorityQueue<FluidManipulationBehaviour.BlockPosEntry> queue;

    @Shadow
    List<FluidManipulationBehaviour.BlockPosEntry> validationFrontier;

    @Override
    public Fluid mobhose$getFluid() {
        return fluid;
    }

    @Override
    public void mobhose$setFluid(Fluid fluid) {
        this.fluid = fluid;
    }

    @Override
    public boolean mobhose$isWorkQueueClean() {
        return queue.isEmpty() && validationFrontier.isEmpty();
    }
}
