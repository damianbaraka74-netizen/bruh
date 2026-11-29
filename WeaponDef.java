package com.example.arenashowdown.weapons;

/** One selectable piece of equipment. All keys / item ids come from the installed mod jars. */
public final class WeaponDef {
    public enum Kind {
        /** tacz:modern_kinetic_gun with NBT GunId = key (TaCZ default pack and gun packs such as L6D7). */
        TACZ_GUN,
        /** lrtactical:melee with NBT MeleeWeaponId = key (LesRaisins and Delta Force pack). */
        LR_MELEE,
        /** lrtactical:throwable with NBT ThrowableId = key. */
        LR_THROWABLE,
        /** lrtactical:consumable with NBT ConsumableId = key. */
        LR_CONSUMABLE,
        /** A plain registered item (L6D7 melee / throwables / supplies). */
        ITEM
    }

    public final String key;
    public final Slot slot;
    public final Kind kind;
    public final String itemId;
    public final String name;
    public final String desc;
    public final String category;
    public final String source;
    public int unlockLevel = 1;

    public WeaponDef(String key, Slot slot, Kind kind, String itemId, String name, String desc, String category, String source) {
        this.key = key;
        this.slot = slot;
        this.kind = kind;
        this.itemId = itemId;
        this.name = name;
        this.desc = desc;
        this.category = category;
        this.source = source;
    }
}
