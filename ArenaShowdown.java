package com.example.arenashowdown;

import com.example.arenashowdown.client.ClientPrefs;
import com.example.arenashowdown.net.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ArenaShowdown.MODID)
public class ArenaShowdown {
    public static final String MODID = "arenashowdown";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ArenaShowdown() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITY_TYPES.register(bus);
        bus.addListener(ModEntities::attributes);
        bus.addListener(this::commonSetup);
        MinecraftForge.EVENT_BUS.register(new ArenaEvents());
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientPrefs.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent e) {
        e.enqueueWork(ModNetwork::register);
    }
}
