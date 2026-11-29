package com.example.arenashowdown.weapons;

import com.example.arenashowdown.data.PlayerProfile;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Applies a player's saved four-slot loadout to the real hotbar. */
public final class Loadout {
    public static final int RESERVE_MAGAZINES = 3;

    private Loadout() {
    }

    /** The weapon that will really be given for this slot (falls back to a default if the saved one is unusable). */
    public static WeaponDef resolve(PlayerProfile profile, Slot slot, boolean locks) {
        WeaponDef d = WeaponCatalog.get(profile.loadout[slot.ordinal()]);
        if (d == null || d.slot != slot || !WeaponCatalog.usable(d, profile.level(), locks)) {
            d = WeaponCatalog.defaultFor(slot, profile.level(), locks);
        }
        return d;
    }

    /** Fills hotbar slots 0-3 (primary, secondary, melee, utility) and reserve ammo from slot 9 upward. */
    public static void give(ServerPlayer p, PlayerProfile profile, boolean locks) {
        Inventory inv = p.getInventory();
        int ammoSlot = 9;
        for (Slot s : Slot.values()) {
            WeaponDef d = resolve(profile, s, locks);
            if (d == null) continue;
            ItemStack st = StackFactory.build(d);
            if (st.isEmpty()) continue;
            inv.setItem(s.hotbar(), st);
            for (ItemStack ammo : StackFactory.reserveAmmo(d, RESERVE_MAGAZINES)) {
                if (!ammo.isEmpty() && ammoSlot < 36) inv.setItem(ammoSlot++, ammo);
            }
        }
        inv.selected = 0;
    }
}
