package com.jykito.industrialcore.module;

import com.jykito.industrialcore.item.ModDataComponents;
import com.jykito.industrialcore.item.custom.NexiteArmorItem;
import com.jykito.industrialcore.item.custom.PlasmaArmorItem;
import net.minecraft.world.item.ItemStack;

/** Energy of a Nexite or Plasma piece, with the battery module doubling the chestplate's store. */
public final class SuitEnergy {
    private SuitEnergy() {}

    /** Store of the piece without modules. */
    public static int baseCapacity(ItemStack s) {
        if (s.getItem() instanceof NexiteArmorItem) return NexiteArmorItem.CAPACITY;
        if (s.getItem() instanceof PlasmaArmorItem) return PlasmaArmorItem.CAPACITY;
        return 0;
    }

    public static int capacity(ItemStack s) {
        int base = baseCapacity(s);
        return ModuleData.has(s, ArmorModule.BATTERY) ? base * 2 : base;
    }

    public static int get(ItemStack s) {
        return s.getOrDefault(ModDataComponents.ENERGY.get(), 0);
    }

    public static void set(ItemStack s, int amount) {
        s.set(ModDataComponents.ENERGY.get(), Math.max(0, Math.min(amount, capacity(s))));
    }

    /** Takes the amount if the piece has it all; otherwise takes nothing and returns false. */
    public static boolean drain(ItemStack s, int amount) {
        if (amount <= 0) return true;
        int e = get(s);
        if (e < amount) return false;
        set(s, e - amount);
        return true;
    }
}
