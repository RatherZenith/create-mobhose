package io.github.ratherzenith.mobhose.logic;

import javax.annotation.Nullable;

import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;

import io.github.ratherzenith.mobhose.config.MobHoseConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;

/**
 * Resolves which fluid (if any) the mob sitting on a given Seat should grant to the Hose Pulley.
 */
public final class SeatRuleResolver {

    private SeatRuleResolver() {}

    /**
     * @param level   server level
     * @param seatPos block position of the Seat below the hose tip
     * @return the fluid to extract infinitely, or {@code null} when the seat/rule does not match
     */
    @Nullable
    public static Fluid resolveFluid(Level level, BlockPos seatPos) {
        if (!MobHoseConfig.isEnabled())
            return null;
        if (!(level.getBlockState(seatPos).getBlock() instanceof SeatBlock))
            return null;

        for (SeatEntity seat : level.getEntitiesOfClass(SeatEntity.class, new AABB(seatPos))) {
            Entity rider = seat.getFirstPassenger();
            if (rider == null)
                continue;
            MobHoseConfig.Rule rule = MobHoseConfig.findRule(rider);
            if (rule == null)
                continue;
            if (rule.dinnerbone() && !isDinnerbone(rider))
                continue;
            return rule.fluid();
        }
        return null;
    }

    /**
     * Matches the vanilla easter egg: a name tag reading "Dinnerbone" or "Grumm" flips the model.
     * Both names are accepted regardless of case.
     */
    public static boolean isDinnerbone(Entity entity) {
        Component name = entity.getName();
        if (name == null)
            return false;
        String plain = name.getString();
        return plain.equalsIgnoreCase("dinnerbone") || plain.equalsIgnoreCase("grumm");
    }
}
