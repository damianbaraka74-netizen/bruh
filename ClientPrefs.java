package com.example.arenashowdown.client;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-side preferences (volume of arena sounds, UI scale, UI animations). Contains no client-only classes. */
public final class ClientPrefs {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue VOLUME;
    public static final ForgeConfigSpec.IntValue SCALE;
    public static final ForgeConfigSpec.BooleanValue ANIM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        VOLUME = b.comment("Volume of arena UI / announcement sounds (0-100)").defineInRange("volume", 80, 0, 100);
        SCALE = b.comment("Arena menu size as a percentage of the largest size that fits the screen (50-100)").defineInRange("guiScale", 100, 50, 100);
        ANIM = b.comment("Animate menu transitions").define("animations", true);
        SPEC = b.build();
    }

    private ClientPrefs() {
    }
}
