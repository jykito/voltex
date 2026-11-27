package com.jykito.industrialcore.event;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.item.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.item.Item;

/**
 * Forwards old registry IDs to new ones on rename. A lookup of an alias resolves to its target, so a renamed item
 * in an existing save turns into the new one in place instead of disappearing.
 *
 * ⚠ On EVERY item rename (registry ID change) add a line here. Keep the entries FOREVER: old saves keep turning up
 *   for a long time, and an alias is cheap.
 * ⚠ Aliases must be added before the registries fire, so {@link #register()} runs from the mod constructor.
 */
public final class ItemRemaps {
    private ItemRemaps() {}

    public static void register() {
        item("energy_crystal",   ModItems.FLUX_CORE);   // 2026-07: crystal -> core rebrand
        item("lapotron_crystal", ModItems.PLASMA_CORE);

        // 2026-08: connectors removed, upgrades now go into the hub
        item("connector_upgrade_t1", ModItems.HUB_UPGRADE_T1);
        item("connector_upgrade_t2", ModItems.HUB_UPGRADE_T2);
        item("connector_upgrade_t3", ModItems.HUB_UPGRADE_T3);

        // 2026-09: the nuclear branch was cut (2.1.0). Uranium ore already sits in generated worlds,
        // so it turns into stone, otherwise the veins would become voids underground. The ore item goes the same way.
        // The rest of the branch was removed with no replacement: unknown entries are dropped on load.
        vanilla("uranium_ore", "stone");
        vanilla("deepslate_uranium_ore", "deepslate");

        // 2026-11: the upgrade blocks got tiers; speed is speed I, energy efficiency became «no pause»
        block("mechanism_speed", ModBlocks.MECHANISM_SPEED_1, ModItems.MECHANISM_SPEED_1_ITEM);
        block("mechanism_efficiency", ModBlocks.MECHANISM_NO_PAUSE, ModItems.MECHANISM_NO_PAUSE_ITEM);

        // 2026-11: the distant controller was removed with the magnet's field; the item gives back its main part.
        // The placed block needs no alias: an unknown block in a chunk loads as air and its block entity is skipped,
        // vanilla only logs a recoverable error for that chunk section.
        item("distant_controller", ModItems.MAGNET_COPPER_COIL);

        // 2026-11: structural glass was removed (no structure takes it any more); placed and carried glass turns
        // into the casing of its tier
        block("structural_glass", ModBlocks.MULTIBLOCK_CASING, ModItems.MULTIBLOCK_CASING_ITEM);
        block("structural_glass_advanced", ModBlocks.MULTIBLOCK_CASING_ADVANCED, ModItems.MULTIBLOCK_CASING_ADVANCED_ITEM);
    }

    /** A renamed block: placed ones and the item both go to the new ID. */
    private static void block(String oldPath, DeferredHolder<net.minecraft.world.level.block.Block, ? extends net.minecraft.world.level.block.Block> target,
                              DeferredHolder<Item, ? extends Item> item) {
        ModBlocks.BLOCKS.addAlias(id(oldPath), target.getId());
        ModItems.ITEMS.addAlias(id(oldPath), item.getId());
    }

    private static void item(String oldPath, DeferredHolder<Item, ? extends Item> target) {
        ModItems.ITEMS.addAlias(id(oldPath), target.getId());
    }

    /** Block and its item both go to the vanilla block of the same name. */
    private static void vanilla(String oldPath, String vanillaPath) {
        ResourceLocation to = ResourceLocation.withDefaultNamespace(vanillaPath);
        ModBlocks.BLOCKS.addAlias(id(oldPath), to);
        ModItems.ITEMS.addAlias(id(oldPath), to);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, path);
    }
}
