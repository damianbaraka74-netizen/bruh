package com.example.arenashowdown.weapons;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Reflection bridge to TaCZ and LesRaisins Tactical.
 * Every class / method name used here was read from the installed jars
 * (tacz 1.2.0 hotfix, lrtactical 0.4.4). Nothing is a compile-time dependency, so the mod
 * keeps working if any of them is missing.
 */
public final class ModBridge {
    private static final Logger LOG = LogUtils.getLogger();
    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    private ModBridge() {
    }

    public static boolean tacz() {
        return ModList.get().isLoaded("tacz");
    }

    public static boolean lrTactical() {
        return ModList.get().isLoaded("lrtactical");
    }

    public static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Items.AIR;
        Item i = ForgeRegistries.ITEMS.getValue(rl);
        return i == null ? Items.AIR : i;
    }

    private static void warnOnce(String what, Throwable t) {
        if (WARNED.add(what)) {
            LOG.warn("[ArenaShowdown] integration call failed ({}): {}", what, t.toString());
        }
    }

    // ------------------------------------------------------------------ TaCZ

    /** TimelessAPI.getCommonGunIndex(id).getGunData() or null. */
    private static Object gunData(ResourceLocation id) {
        if (!tacz()) return null;
        try {
            Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
            Method m = api.getMethod("getCommonGunIndex", ResourceLocation.class);
            Object opt = m.invoke(null, id);
            if (opt instanceof Optional<?> o && o.isPresent()) {
                Object index = o.get();
                return index.getClass().getMethod("getGunData").invoke(index);
            }
        } catch (Throwable t) {
            warnOnce("TimelessAPI.getCommonGunIndex", t);
        }
        return null;
    }

    public static boolean hasGun(ResourceLocation id) {
        return gunData(id) != null;
    }

    public static int magazineSize(ResourceLocation id) {
        Object data = gunData(id);
        if (data != null) {
            try {
                Object v = data.getClass().getMethod("getAmmoAmount").invoke(data);
                if (v instanceof Number n && n.intValue() > 0) return n.intValue();
            } catch (Throwable t) {
                warnOnce("GunData.getAmmoAmount", t);
            }
        }
        return 30;
    }

    public static ResourceLocation ammoId(ResourceLocation gunId) {
        Object data = gunData(gunId);
        if (data != null) {
            try {
                Object v = data.getClass().getMethod("getAmmoId").invoke(data);
                if (v instanceof ResourceLocation rl) return rl;
                if (v != null) return ResourceLocation.tryParse(v.toString());
            } catch (Throwable t) {
                warnOnce("GunData.getAmmoId", t);
            }
        }
        return null;
    }

    public static ItemStack gunStack(ResourceLocation gunId) {
        if (!tacz()) return ItemStack.EMPTY;
        int mag = magazineSize(gunId);
        try {
            Class<?> b = Class.forName("com.tacz.guns.api.item.builder.GunItemBuilder");
            Object builder = b.getMethod("create").invoke(null);
            b.getMethod("setId", ResourceLocation.class).invoke(builder, gunId);
            b.getMethod("setAmmoCount", int.class).invoke(builder, mag);
            b.getMethod("setAmmoInBarrel", boolean.class).invoke(builder, true);
            Object stack = b.getMethod("build").invoke(builder);
            if (stack instanceof ItemStack s && !s.isEmpty()) return s;
        } catch (Throwable t) {
            warnOnce("GunItemBuilder", t);
        }
        // Fallback: same NBT keys TaCZ's GunItemDataAccessor uses.
        Item gun = item("tacz:modern_kinetic_gun");
        if (gun == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(gun);
        CompoundTag tag = s.getOrCreateTag();
        tag.putString("GunId", gunId.toString());
        tag.putInt("GunCurrentAmmoCount", mag);
        tag.putBoolean("HasBulletInBarrel", true);
        return s;
    }

    public static ItemStack ammoStack(ResourceLocation ammoId, int count) {
        if (!tacz() || ammoId == null) return ItemStack.EMPTY;
        try {
            Class<?> b = Class.forName("com.tacz.guns.api.item.builder.AmmoItemBuilder");
            Object builder = b.getMethod("create").invoke(null);
            b.getMethod("setId", ResourceLocation.class).invoke(builder, ammoId);
            b.getMethod("setCount", int.class).invoke(builder, count);
            Object stack = b.getMethod("build").invoke(builder);
            if (stack instanceof ItemStack s && !s.isEmpty()) return s;
        } catch (Throwable t) {
            warnOnce("AmmoItemBuilder", t);
        }
        Item ammo = item("tacz:ammo");
        if (ammo == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(ammo, count);
        s.getOrCreateTag().putString("AmmoId", ammoId.toString());
        return s;
    }

    // ------------------------------------------------------- LesRaisins Tactical

    /**
     * Asks LrTacticalAPI whether an index for this id is loaded.
     * kind is "Melee", "Throwable" or "Consumable" (getMeleeIndex / getThrowableIndex / getConsumableIndex).
     * If the call cannot be made the result is "unknown" and we assume present.
     */
    public static boolean lrIndexPresent(String kind, ResourceLocation id) {
        if (!lrTactical()) return false;
        try {
            Class<?> api = Class.forName("me.xjqsh.lrtactical.api.LrTacticalAPI");
            for (Method m : api.getMethods()) {
                if (m.getName().equals("get" + kind + "Index") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == ResourceLocation.class
                        && java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                    Object r = m.invoke(null, id);
                    if (r instanceof Optional<?> o) return o.isPresent();
                    return r != null;
                }
            }
        } catch (Throwable t) {
            warnOnce("LrTacticalAPI.get" + kind + "Index", t);
        }
        return true;
    }
}
