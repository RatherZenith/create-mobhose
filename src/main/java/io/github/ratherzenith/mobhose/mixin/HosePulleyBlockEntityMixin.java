package io.github.ratherzenith.mobhose.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.fluids.hosePulley.HosePulleyBlockEntity;
import com.simibubi.create.content.fluids.transfer.FluidDrainingBehaviour;

import io.github.ratherzenith.mobhose.config.MobHoseConfig;
import io.github.ratherzenith.mobhose.duck.DrainingAccess;
import io.github.ratherzenith.mobhose.duck.ManipulationAccess;
import io.github.ratherzenith.mobhose.logic.SeatRuleResolver;
import net.createmod.catnip.animation.LerpedFloat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/**
 * Server side hook on the Hose Pulley.
 *
 * <p>Every time the pulley is about to sync its data (lazy tunnel every 10 ticks while the hose is
 * at rest, plus any state change), we look at the block right below the hose tip. If it is a Create
 * Seat holding a mob with a matching rule in {@code mobhose.tmol}, the drainer behaviour is put into
 * the exact same "infinite" state Create itself uses for bottomless pools. All the extraction logic
 * (fluid handler, pipes, sounds, splash effects, goggle hint) then works untouched.
 */
@Mixin(HosePulleyBlockEntity.class)
public abstract class HosePulleyBlockEntityMixin {

    @Unique
    private static final float MOBHOSE$OFFSET_EPSILON = 1.0e-3f;

    @Shadow
    private FluidDrainingBehaviour drainer;

    @Shadow
    LerpedFloat offset;

    @Shadow
    boolean isMoving;

    /** Set while we forced the drainer into its infinite state; persisted so reloads can clean up. */
    @Unique
    private boolean mobhose$forced;

    /** Re-entrancy guard: drainer.reset() / sendData() calls back into this hook. */
    @Unique
    private boolean mobhose$applying;

    @Inject(method = "sendData", at = @At("HEAD"))
    private void mobhose$beforeSendData(CallbackInfo ci) {
        if (mobhose$applying)
            return;
        HosePulleyBlockEntity self = (HosePulleyBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null || level.isClientSide)
            return;

        mobhose$applying = true;
        try {
            MobHoseConfig.pollReload();
            mobhose$refreshInfiniteExtraction(self, level);
        } finally {
            mobhose$applying = false;
        }
    }

    @Unique
    private void mobhose$refreshInfiniteExtraction(HosePulleyBlockEntity self, Level level) {
        Fluid wanted = null;
        BlockPos tipPos = null;

        if (!isMoving) {
            float off = offset.getValue();
            int distance = (int) Math.ceil(off);
            // The hose is at rest against a block only when its extension is a whole number of blocks.
            if (off >= 0.0f && Math.abs(off - distance) <= MOBHOSE$OFFSET_EPSILON) {
                // Same position the pulley's fluid handler uses as its extraction root.
                BlockPos candidateTip = self.getBlockPos().below(distance);
                Fluid fluid = SeatRuleResolver.resolveFluid(level, candidateTip.below());
                if (fluid != null) {
                    tipPos = candidateTip;
                    wanted = fluid;
                }
            }
        }

        if (wanted != null) {
            if (!mobhose$forced || !mobhose$matchesForcedState(wanted, tipPos)) {
                mobhose$forceState(wanted, tipPos);
                mobhose$forced = true;
            }
        } else if (mobhose$forced) {
            mobhose$forced = false;
            drainer.reset();
        }
    }

    @Unique
    private boolean mobhose$matchesForcedState(Fluid wanted, BlockPos tipPos) {
        ManipulationAccess manipulation = (ManipulationAccess) (Object) drainer;
        DrainingAccess draining = (DrainingAccess) (Object) drainer;
        return manipulation.mobhose$isInfinite()
            && draining.mobhose$getFluid() == wanted
            && manipulation.mobhose$isSearchClean()
            && draining.mobhose$isWorkQueueClean()
            && tipPos.equals(manipulation.mobhose$getRootPos());
    }

    @Unique
    private void mobhose$forceState(Fluid wanted, BlockPos tipPos) {
        ManipulationAccess manipulation = (ManipulationAccess) (Object) drainer;
        DrainingAccess draining = (DrainingAccess) (Object) drainer;
        // Wipe whatever the drainer was doing before, then mimic a bottomless source of `wanted`.
        drainer.reset();
        manipulation.mobhose$setInfinite(true);
        manipulation.mobhose$setRootPos(tipPos);
        manipulation.mobhose$clearCounterpartActed();
        draining.mobhose$setFluid(wanted);
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void mobhose$write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (!clientPacket && mobhose$forced)
            compound.putBoolean("MobHoseForced", true);
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void mobhose$read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (!clientPacket)
            mobhose$forced = compound.getBoolean("MobHoseForced");
    }
}
