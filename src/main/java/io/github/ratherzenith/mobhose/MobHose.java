package io.github.ratherzenith.mobhose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.ratherzenith.mobhose.command.MobHoseCommands;
import io.github.ratherzenith.mobhose.config.MobHoseConfig;
import io.github.ratherzenith.mobhose.network.MobHoseNetwork;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Mob Hose - server-side addon for Create's Hose Pulley.
 *
 * <p>When the Hose Pulley comes to rest on a Create Seat, the mob sitting on that seat decides
 * whether the pulley starts Create's native infinite fluid extraction, driven by {@code mobhose.tmol}.
 */
@Mod(MobHose.MOD_ID)
public class MobHose {

    public static final String MOD_ID = "mobhose";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public MobHose() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(MobHose::commonSetup);
        MinecraftForge.EVENT_BUS.addListener(MobHoseCommands::onRegisterCommands);
        // Optional rule-sync channel (clients without the mod are accepted) and change broadcasts.
        MobHoseNetwork.register();
        MobHoseConfig.setChangeListener(MobHoseNetwork::broadcastRules);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(MobHoseConfig::load);
        LOGGER.info("{} loaded", MOD_ID);
    }
}
