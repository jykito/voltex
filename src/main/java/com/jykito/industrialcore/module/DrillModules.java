package com.jykito.industrialcore.module;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the drill modules do. Fortune, silk touch and efficiency are written onto the drill as its real enchantments, so
 * every loot table and the dig speed treat them as vanilla does; anything else enchanted on a drill (books from before
 * the modules) is removed. Vanilla enchanting of drills is closed in EnergyDrillItem and ModuleEvents (anvil).
 */
public final class DrillModules {
    private DrillModules() {}

    /** The enchantments the installed modules stand for. */
    public static Map<Enchantment, Integer> wanted(ItemStack drill) {
        Map<Enchantment, Integer> m = new LinkedHashMap<>();
        int fortune = ModuleData.level(drill, DrillModule.FORTUNE);
        if (fortune > 0) m.put(Enchantments.BLOCK_FORTUNE, fortune);
        if (ModuleData.level(drill, DrillModule.SILK_TOUCH) > 0) m.put(Enchantments.SILK_TOUCH, 1);
        int efficiency = ModuleData.level(drill, DrillModule.EFFICIENCY);
        if (efficiency > 0) m.put(Enchantments.BLOCK_EFFICIENCY, efficiency);
        return m;
    }

    /** Makes the drill's enchantments exactly what its modules say. Returns true if anything changed. */
    public static boolean syncEnchantments(ItemStack drill) {
        Map<Enchantment, Integer> want = wanted(drill);
        if (EnchantmentHelper.getEnchantments(drill).equals(want)) return false;
        EnchantmentHelper.setEnchantments(want, drill);
        return true;
    }

    /** Energy per block after the energy saving module. */
    public static int cost(ItemStack drill, int base) {
        int lvl = ModuleData.level(drill, DrillModule.ENERGY_SAVING);
        if (lvl <= 0 || base <= 0) return base;
        return Math.max(1, Math.round(base * (100 - lvl * DrillModule.ENERGY_SAVING_PER_LEVEL) / 100f));
    }
}
