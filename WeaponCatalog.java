package com.example.arenashowdown.weapons;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Catalog of every selectable weapon. The ids below were read from the index files of the installed jars:
 *   tacz 1.2.0-hotfix   data/tacz/index/guns            (70 guns)
 *   l6d7-guns 1.1.8     data/l4d2/index/guns            (20 guns) + Java items in namespace l4d2tacz
 *   lrtactical 0.4.4    data/lrtactical/index/{melee,throwable,consumable}
 *   DeltaForce Melee    data/delta_wt/index/melee       (11 melee, uses lrtactical:melee)
 * Whether an entry is actually usable is decided at runtime (mod loaded, index present).
 */
public final class WeaponCatalog {
    private static final List<WeaponDef> ALL = new ArrayList<>();
    private static final Map<String, WeaponDef> BY_KEY = new HashMap<>();
    private static final Map<String, Boolean> AVAIL = new HashMap<>();
    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    /** Heavy explosive / minigun weapons are off by default for arena balance. */
    private static final Set<String> BANNED = Set.of(
            "tacz:minigun", "tacz:rpg7", "tacz:m320", "l4d2:grenade_launcher");

    /** Set on the client from the server's CatalogPacket. */
    private static Set<String> serverKeys;

    private static final String TACZ = "TaCZ";
    private static final String L6D7 = "L6D7 Guns";
    private static final String LRT = "LesRaisins Tactical";
    private static final String DELTA = "Delta Force Melee Pack";

    static {
        // ---- TaCZ default pack (ids from data/tacz/index/guns)
        gun("tacz", "rifle", TACZ, "ak12", "ak47", "ak74m", "aug", "fn_fal", "g36k", "hcar", "hk416d", "hk_g3", "m16a1",
                "m16a4", "m4a1", "mcx_spear_lt", "mk18", "qbz_191", "qbz_95", "qr_24", "scar_h", "scar_l", "type_81", "urgi");
        gun("tacz", "smg", TACZ, "hk_mp5a5", "hk_mp7a1", "p90", "ump45", "uzi", "vector45");
        gun("tacz", "shotgun", TACZ, "aa12", "db_long", "db_short", "m1014", "m1897", "m870", "spas_12");
        gun("tacz", "sniper", TACZ, "ai_awp", "hm50b", "kar98", "m107", "m700", "m95", "mrad", "springfield1873", "svd");
        gun("tacz", "dmr", TACZ, "m1866", "mk14", "scar_mk20", "sks_tactical", "spr15hb");
        gun("tacz", "mg", TACZ, "fn_evolys", "m249", "minigun", "pkm", "rpk");
        gun("tacz", "rpg", TACZ, "m320", "rpg7");
        gun("tacz", "pistol", TACZ, "b93r", "cz75", "deagle", "deagle_golden", "glock_17", "hk_mk23", "lonetrail", "m1911",
                "m9a4", "p320", "rhino357", "taurus500", "taurus943", "tec_9", "timeless50");

        // ---- L6D7 gun pack (namespace l4d2, from data/l4d2/index/guns)
        gun("l4d2", "rifle", L6D7, "ak47", "m16", "scar", "sg552");
        gun("l4d2", "shotgun", L6D7, "auto_shotgun", "chrome_shotgun", "combat_shotgun", "pump_shotgun");
        gun("l4d2", "sniper", L6D7, "awp", "hunting_rifle", "military_sniper", "scout");
        gun("l4d2", "smg", L6D7, "mp5", "silenced_smg", "uzi");
        gun("l4d2", "mg", L6D7, "m60");
        gun("l4d2", "rpg", L6D7, "grenade_launcher");
        gun("l4d2", "pistol", L6D7, "dual_pistols", "magnum", "pistol");

        // ---- Melee: LesRaisins (data/lrtactical/index/melee)
        lr(WeaponDef.Kind.LR_MELEE, Slot.MELEE, "lrtactical", LRT, "Melee Weapon", "baseball_bat", "dagger", "karambit");
        // Delta Force melee pack (data/delta_wt/index/melee) - type lrtactical:normal
        lr(WeaponDef.Kind.LR_MELEE, Slot.MELEE, "delta_wt", DELTA, "Melee Weapon", "annihil", "cobra_vanguard", "executor",
                "mercy", "null_annihil", "polaris", "quenching", "shadowkiller", "silencefd", "thieve_sea", "treasure_kn");
        // L6D7 melee items (MeleeKind enum in io.github.l4d2tacz.melee, registered under namespace l4d2tacz)
        item(Slot.MELEE, "l4d2tacz", L6D7, "Melee Weapon", "fireaxe", "katana", "machete", "crowbar", "frying_pan",
                "baseball_bat", "cricket_bat", "tonfa", "golf_club", "electric_guitar", "pitchfork", "shovel", "knife",
                "sledgehammer", "chainsaw");

        // ---- Utility: LesRaisins throwables + consumables (c4 skipped, it needs the detonator item)
        lr(WeaponDef.Kind.LR_THROWABLE, Slot.UTILITY, "lrtactical", LRT, "Throwable", "flash_grenade", "m67", "rgn",
                "molotov", "smoke_grenade");
        lr(WeaponDef.Kind.LR_CONSUMABLE, Slot.UTILITY, "lrtactical", LRT, "Medical / Consumable", "ai2", "amoxycillin",
                "blood_pack", "carfak", "cms", "condensed_milk", "goldenstar", "ibuprofen", "surv12", "vaseline");
        // L6D7 throwables and healing supplies (ThrowableKind / SupplyKind enums)
        item(Slot.UTILITY, "l4d2tacz", L6D7, "Throwable", "pipe_bomb", "molotov", "bile_jar");
        item(Slot.UTILITY, "l4d2tacz", L6D7, "Medical Supply", "first_aid_kit", "pain_pills", "adrenaline");

        // ---- Progression: first five per slot are level 1, then one more tier every five weapons.
        Map<Slot, Integer> counter = new HashMap<>();
        for (WeaponDef d : ALL) {
            int i = counter.merge(d.slot, 1, Integer::sum) - 1;
            d.unlockLevel = i < 5 ? 1 : Math.min(12, 2 + (i - 5) / 5);
        }
    }

    private WeaponCatalog() {
    }

    // ------------------------------------------------------------------ building

    private static void add(WeaponDef d) {
        ALL.add(d);
        BY_KEY.put(d.key, d);
    }

    private static void gun(String ns, String type, String source, String... ids) {
        for (String id : ids) {
            Slot slot = type.equals("pistol") ? Slot.SECONDARY : Slot.PRIMARY;
            String label = typeLabel(type);
            add(new WeaponDef(ns + ":" + id, slot, WeaponDef.Kind.TACZ_GUN, "tacz:modern_kinetic_gun", pretty(id),
                    label + " from " + source + ". Uses TaCZ ammo, reload and animations.", label, source));
        }
    }

    private static void lr(WeaponDef.Kind kind, Slot slot, String ns, String source, String label, String... ids) {
        String itemId = switch (kind) {
            case LR_MELEE -> "lrtactical:melee";
            case LR_THROWABLE -> "lrtactical:throwable";
            default -> "lrtactical:consumable";
        };
        for (String id : ids) {
            add(new WeaponDef(ns + ":" + id, slot, kind, itemId, pretty(id), label + " from " + source + ".", label, source));
        }
    }

    private static void item(Slot slot, String ns, String source, String label, String... ids) {
        for (String id : ids) {
            add(new WeaponDef(ns + ":" + id, slot, WeaponDef.Kind.ITEM, ns + ":" + id, pretty(id),
                    label + " from " + source + ".", label, source));
        }
    }

    private static String typeLabel(String t) {
        return switch (t) {
            case "rifle" -> "Assault Rifle";
            case "smg" -> "Submachine Gun";
            case "shotgun" -> "Shotgun";
            case "sniper" -> "Sniper Rifle";
            case "dmr" -> "Marksman Rifle";
            case "mg" -> "Machine Gun";
            case "rpg" -> "Launcher";
            default -> "Pistol";
        };
    }

    static String pretty(String id) {
        StringBuilder sb = new StringBuilder();
        for (String tok : id.split("_")) {
            if (tok.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            boolean acronym = tok.length() <= 3 || tok.chars().anyMatch(Character::isDigit);
            sb.append(acronym ? tok.toUpperCase() : Character.toUpperCase(tok.charAt(0)) + tok.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ queries

    public static List<WeaponDef> all() {
        return ALL;
    }

    public static WeaponDef get(String key) {
        return key == null ? null : BY_KEY.get(key);
    }

    public static List<WeaponDef> bySlot(Slot slot) {
        List<WeaponDef> out = new ArrayList<>();
        for (WeaponDef d : ALL) {
            if (d.slot == slot && isAvailable(d)) out.add(d);
        }
        return out;
    }

    public static boolean isBanned(WeaponDef d) {
        return BANNED.contains(d.key);
    }

    public static boolean isAvailable(WeaponDef d) {
        if (isBanned(d)) return false;
        if (serverKeys != null) return serverKeys.contains(d.key);
        return localAvailable(d);
    }

    public static boolean localAvailable(WeaponDef d) {
        return AVAIL.computeIfAbsent(d.key, k -> compute(d));
    }

    private static boolean compute(WeaponDef d) {
        if (ModBridge.item(d.itemId) == Items.AIR) return false;
        ResourceLocation rl = ResourceLocation.tryParse(d.key);
        if (rl == null) return false;
        return switch (d.kind) {
            case TACZ_GUN -> ModBridge.hasGun(rl);
            case LR_MELEE -> ModBridge.lrIndexPresent("Melee", rl);
            case LR_THROWABLE -> ModBridge.lrIndexPresent("Throwable", rl);
            case LR_CONSUMABLE -> ModBridge.lrIndexPresent("Consumable", rl);
            case ITEM -> true;
        };
    }

    /** Forget cached availability and icons (call after resources / gun packs have loaded). */
    public static void refresh() {
        AVAIL.clear();
        ICONS.clear();
    }

    public static Set<String> availableKeys() {
        Set<String> keys = new LinkedHashSet<>();
        for (WeaponDef d : ALL) {
            if (!isBanned(d) && localAvailable(d)) keys.add(d.key);
        }
        return keys;
    }

    public static void setServerKeys(Set<String> keys) {
        serverKeys = keys;
        ICONS.clear();
    }

    public static ItemStack icon(WeaponDef d) {
        return ICONS.computeIfAbsent(d.key, k -> {
            try {
                return StackFactory.build(d);
            } catch (Throwable t) {
                return ItemStack.EMPTY;
            }
        });
    }

    public static boolean usable(WeaponDef d, int level, boolean locks) {
        return d != null && isAvailable(d) && (!locks || level >= d.unlockLevel);
    }

    public static WeaponDef defaultFor(Slot slot, int level, boolean locks) {
        String pref = switch (slot) {
            case PRIMARY -> "tacz:ak47";
            case SECONDARY -> "tacz:glock_17";
            case MELEE -> "lrtactical:karambit";
            case UTILITY -> "lrtactical:flash_grenade";
        };
        WeaponDef d = get(pref);
        if (d != null && usable(d, level, locks)) return d;
        for (WeaponDef w : ALL) {
            if (w.slot == slot && usable(w, level, locks)) return w;
        }
        return null;
    }
}
