package com.jykito.industrialcore.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * What the drill modules do. Fortune, silk touch and efficiency are written onto the drill as its real enchantments, so
 * every loot table and the dig speed treat them as vanilla does; anything else enchanted on a drill (books from before
 * the modules) is removed. Vanilla enchanting of drills is closed in EnergyDrillItem and ArmorModuleEvents (anvil).
 */
public final class DrillModules {
    private DrillModules() {}

    /** The enchantments the installed modules stand for. */
    public static ItemEnchantments wanted(ItemStack drill, HolderLookup.Provider registries) {
        HolderLookup.RegistryLookup<Enchantment> reg = registries.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        put(m, reg, Enchantments.FORTUNE, ModuleData.level(drill, DrillModule.FORTUNE));
        put(m, reg, Enchantments.SILK_TOUCH, ModuleData.level(drill, DrillModule.SILK_TOUCH) > 0 ? 1 : 0);
        put(m, reg, Enchantments.EFFICIENCY, ModuleData.level(drill, DrillModule.EFFICIENCY));
        return m.toImmutable();
    }

    private static void put(ItemEnchantments.Mutable m, HolderLookup.RegistryLookup<Enchantment> reg, ResourceKey<Enchantment> key, int level) {
        if (level > 0) reg.get(key).ifPresent(h -> m.set(h, level));
    }

    /** Makes the drill's enchantments exactly what its modules say. Returns true if anything changed. */
    public static boolean syncEnchantments(ItemStack drill, HolderLookup.Provider registries) {
        ItemEnchantments want = wanted(drill, registries);
        if (EnchantmentHelper.getEnchantmentsForCrafting(drill).equals(want)) return false;
        EnchantmentHelper.setEnchantments(drill, want);
        return true;
    }

    /** Energy per block after the energy saving module. */
    public static int cost(ItemStack drill, int base) {
        int lvl = ModuleData.level(drill, DrillModule.ENERGY_SAVING);
        if (lvl <= 0 || base <= 0) return base;
        return Math.max(1, Math.round(base * (100 - lvl * DrillModule.ENERGY_SAVING_PER_LEVEL) / 100f));
    }
}
