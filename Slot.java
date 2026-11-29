package com.example.arenashowdown.weapons;

/** The four loadout slots. The ordinal is also the hotbar index the item is placed in. */
public enum Slot {
    PRIMARY("PRIMARY"),
    SECONDARY("SECONDARY"),
    MELEE("MELEE"),
    UTILITY("UTILITY");

    public final String label;

    Slot(String label) {
        this.label = label;
    }

    public int hotbar() {
        return ordinal();
    }

    public static Slot byIndex(int i) {
        Slot[] v = values();
        return v[Math.floorMod(i, v.length)];
    }
}
