package io.github.ratherzenith.mobhose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.ratherzenith.mobhose.config.MobHoseConfig;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Mob Hose - server-side addon for Create's Hose Pulley (NeoForge 1.21.1).
 *
 * <p>When the Hose Pulley comes to rest on a Create Seat, the mob sitting on that seat decides
 * whether the pulley starts Create's native infinite fluid extraction, driven by {@code mobhose.tmol}.
 */
@Mod(MobHose.MOD_ID)
public class MobHose {

    public static final String MOD_ID = "mobhose";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public MobHose(IEventBus modBus, ModContainer modContainer) {
        modBus.addListener(MobHose::commonSetup);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(MobHoseConfig::load);
        LOGGER.info("{} loaded", MOD_ID);
    }
}
