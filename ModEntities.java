package com.example.arenashowdown;

import com.example.arenashowdown.bot.ArenaBot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ArenaShowdown.MODID);

    public static final RegistryObject<EntityType<ArenaBot>> BOT = ENTITY_TYPES.register("arena_bot",
            () -> EntityType.Builder.<ArenaBot>of(ArenaBot::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("arena_bot"));

    private ModEntities() {
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(BOT.get(), ArenaBot.createAttributes().build());
    }
}
