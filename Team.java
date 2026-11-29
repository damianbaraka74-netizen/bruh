package com.example.arenashowdown.match;

import net.minecraft.ChatFormatting;

public enum Team {
    RED("RED", ChatFormatting.RED, 0xFFE0453A, 0xB02E26),
    BLUE("BLUE", ChatFormatting.BLUE, 0xFF3A7BE0, 0x3C44AA);

    public final String label;
    public final ChatFormatting format;
    public final int argb;
    public final int dye;

    Team(String label, ChatFormatting format, int argb, int dye) {
        this.label = label;
        this.format = format;
        this.argb = argb;
        this.dye = dye;
    }

    public Team other() {
        return this == RED ? BLUE : RED;
    }

    public static Team byIndex(int i) {
        return i == 1 ? BLUE : RED;
    }
}
