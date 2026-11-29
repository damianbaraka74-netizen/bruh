package com.example.arenashowdown.weapons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Builds real item stacks for catalog entries using each mod's own data format. */
public final class StackFactory {
    private StackFactory() {
    }

    public static ItemStack build(WeaponDef def) {
        if (def == null) return ItemStack.EMPTY;
        ResourceLocation key = ResourceLocation.tryParse(def.key);
        if (key == null) return ItemStack.EMPTY;
        ItemStack stack;
        switch (def.kind) {
            case TACZ_GUN -> stack = ModBridge.gunStack(key);
            case LR_MELEE -> stack = tagged(def, "MeleeWeaponId");
            case LR_THROWABLE -> stack = tagged(def, "ThrowableId");
            case LR_CONSUMABLE -> stack = tagged(def, "ConsumableId");
            default -> {
                Item item = ModBridge.item(def.itemId);
                stack = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            }
        }
        if (!stack.isEmpty() && (def.slot == Slot.MELEE)) {
            stack.getOrCreateTag().putBoolean("Unbreakable", true);
        }
        return stack;
    }

    private static ItemStack tagged(WeaponDef def, String tagKey) {
        Item item = ModBridge.item(def.itemId);
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(item);
        CompoundTag tag = s.getOrCreateTag();
        tag.putString(tagKey, def.key);
        return s;
    }

    /** Reserve ammo for guns, split into legal stack sizes. Empty list for non-guns. */
    public static List<ItemStack> reserveAmmo(WeaponDef def, int magazines) {
        List<ItemStack> out = new ArrayList<>();
        if (def == null || def.kind != WeaponDef.Kind.TACZ_GUN) return out;
        ResourceLocation gun = ResourceLocation.tryParse(def.key);
        if (gun == null) return out;
        ResourceLocation ammoId = ModBridge.ammoId(gun);
        if (ammoId == null) return out;
        int total = ModBridge.magazineSize(gun) * magazines;
        ItemStack probe = ModBridge.ammoStack(ammoId, 1);
        if (probe.isEmpty()) return out;
        int max = Math.max(1, probe.getMaxStackSize());
        while (total > 0) {
            int n = Math.min(max, total);
            out.add(ModBridge.ammoStack(ammoId, n));
            total -= n;
        }
        return out;
    }
}
