package io.github.ratherzenith.mobhose.client;

import java.util.ArrayList;
import java.util.List;

import io.github.ratherzenith.mobhose.MobHose;
import io.github.ratherzenith.mobhose.compat.jei.MobExtractionRecipe;
import io.github.ratherzenith.mobhose.network.RuleSyncPacket;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Client side cache of the rules sent by the server, used as the single source of truth for the
 * JEI recipes. The local {@code config/mobhose.tmol} on the client is never read for recipes.
 *
 * <p>This class deliberately references no JEI types: a client with Mobhose but without JEI still
 * receives and stores the snapshot without loading any JEI class. When JEI is present its plugin
 * installs a {@link RecipeApplier} that mirrors the list into JEI's live recipe manager.
 */
@Mod.EventBusSubscriber(modid = MobHose.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientRuleSync {

    /** Implemented by the JEI integration; only set while JEI's runtime is available. */
    public interface RecipeApplier {
        void apply(List<MobExtractionRecipe> desired);
    }

    private static volatile List<MobExtractionRecipe> desired = List.of();
    private static volatile RecipeApplier applier;

    private ClientRuleSync() {}

    /** Handles a {@link RuleSyncPacket} from the server. Runs on the client thread. */
    public static void accept(boolean enabled, List<RuleSyncPacket.Entry> entries) {
        List<MobExtractionRecipe> recipes = new ArrayList<>();
        if (enabled) {
            for (RuleSyncPacket.Entry entry : entries) {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(entry.mob());
                Fluid fluid = ForgeRegistries.FLUIDS.getValue(entry.fluid());
                if (type == null || fluid == null || fluid == Fluids.EMPTY)
                    continue;
                recipes.add(new MobExtractionRecipe(entry.mob(), type, fluid, entry.dinnerbone()));
            }
        }
        desired = List.copyOf(recipes);
        RecipeApplier current = applier;
        if (current != null)
            current.apply(desired);
    }

    public static List<MobExtractionRecipe> current() {
        return desired;
    }

    /** Called by the JEI plugin when its runtime becomes available. */
    public static void setApplier(RecipeApplier newApplier) {
        applier = newApplier;
        if (newApplier != null)
            newApplier.apply(desired);
    }

    /** Called by the JEI plugin when its runtime goes away. */
    public static void clearApplier(RecipeApplier expected) {
        if (applier == expected)
            applier = null;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        // The rules belonged to the server we just left; clear them so the next server starts fresh.
        desired = List.of();
        RecipeApplier current = applier;
        if (current != null)
            current.apply(List.of());
    }
}
