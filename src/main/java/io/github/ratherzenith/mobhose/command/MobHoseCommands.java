package io.github.ratherzenith.mobhose.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import io.github.ratherzenith.mobhose.config.MobHoseConfig;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Operator-only {@code /mobhose} commands. Every command edits {@code config/mobhose.tmol} itself,
 * so the change is persisted on disk and picked up by the hot-reload path.
 */
public final class MobHoseCommands {

    private static final SuggestionProvider<CommandSourceStack> MOB_IDS = (context, builder) ->
        SharedSuggestionProvider.suggest(
            ForgeRegistries.ENTITY_TYPES.getKeys().stream().map(ResourceLocation::toString), builder);

    private static final SuggestionProvider<CommandSourceStack> FLUID_IDS = (context, builder) ->
        SharedSuggestionProvider.suggest(
            ForgeRegistries.FLUIDS.getKeys().stream()
                .filter(key -> !key.getPath().equals("empty"))
                .map(ResourceLocation::toString),
            builder);

    private static final SuggestionProvider<CommandSourceStack> BOOLEANS =
        (context, builder) -> SharedSuggestionProvider.suggest(new String[] {"true", "false"}, builder);

    private MobHoseCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("mobhose")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("del")
                .then(Commands.argument("mobID", ResourceLocationArgument.id())
                    .suggests(MOB_IDS)
                    .executes(MobHoseCommands::delete)))
            .then(Commands.literal("add")
                .then(Commands.argument("mobID", ResourceLocationArgument.id())
                    .suggests(MOB_IDS)
                    .then(Commands.argument("fluidID", ResourceLocationArgument.id())
                        .suggests(FLUID_IDS)
                        .then(dinnerboneArgument()))))
            .then(Commands.literal("toggle")
                .then(Commands.literal("on").executes(context -> toggle(context, true)))
                .then(Commands.literal("off").executes(context -> toggle(context, false)))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> dinnerboneArgument() {
        return Commands.argument("dinnerbone", BoolArgumentType.bool())
            .suggests(BOOLEANS)
            .executes(MobHoseCommands::add);
    }

    private static int delete(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ResourceLocation mobId = ResourceLocationArgument.getId(context, "mobID");
        if (!MobHoseConfig.removeRule(mobId)) {
            source.sendFailure(Component.literal("No hose extraction rule for " + mobId + "."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Deleted " + mobId + " hose extraction."), true);
        return 1;
    }

    private static int add(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ResourceLocation mobId = ResourceLocationArgument.getId(context, "mobID");
        ResourceLocation fluidId = ResourceLocationArgument.getId(context, "fluidID");
        boolean dinnerbone = BoolArgumentType.getBool(context, "dinnerbone");

        if (!ForgeRegistries.ENTITY_TYPES.containsKey(mobId)) {
            source.sendFailure(Component.literal("Unknown mob: " + mobId));
            return 0;
        }
        Fluid fluid = ForgeRegistries.FLUIDS.getValue(fluidId);
        if (fluid == null || fluid == Fluids.EMPTY) {
            source.sendFailure(Component.literal("Unknown fluid: " + fluidId));
            return 0;
        }

        MobHoseConfig.addRule(mobId, fluid, dinnerbone);
        source.sendSuccess(() -> Component.literal("Added " + fluidId + " extraction from " + mobId + "."), true);
        return 1;
    }

    private static int toggle(CommandContext<CommandSourceStack> context, boolean on) {
        MobHoseConfig.setEnabled(on);
        context.getSource().sendSuccess(
            () -> Component.literal("Mobhose " + (on ? "ENABLED" : "DISABLED")), true);
        return 1;
    }
}
