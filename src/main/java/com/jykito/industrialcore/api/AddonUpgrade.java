package com.jykito.industrialcore.api;

import com.jykito.industrialcore.item.upgrade.MachineUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * An upgrade item of an add-on that Voltex's machines take in their upgrade slots and read (API 5). Implement it on the
 * item; nothing has to be registered.
 * <p>
 * Every Voltex machine with upgrade slots (the processing machines, the electric furnace, the phase splitter, the rod
 * fabricator, the capsule filler, the fluid enricher, the liquefier, the crystallizer, the ore washer, the cultivators,
 * the stone generator, the bioreactor, the blast furnace, the fluid generators, the miner core) takes the item where
 * {@link #worksIn} says so, and on each of its server ticks:
 * <ul>
 *   <li>takes the effects of every add-on upgrade in its slots ({@link #apply}) into the same {@link MachineUpgrades}
 *       snapshot as its own upgrades, so speed, energy and parallels act as Voltex's own do;</li>
 *   <li>keeps each of its input tanks full of a fluid an upgrade made endless ({@link UpgradeEffects#endlessFluid});
 *       an endless tank never feeds a pipe (the crystallizer shuts its tank to draining pipes while it is endless);</li>
 *   <li>calls {@link #tick} for every add-on upgrade stack, for an effect of the add-on's own.</li>
 * </ul>
 * Add-on machines that take their snapshot with {@link MachineUpgrades#scan} get the same effects; they read the
 * add-on's own values with {@link MachineUpgrades#value} and call {@link MachineUpgrades#keepFull} and
 * {@link MachineUpgrades#tickAddons} themselves.
 */
public interface AddonUpgrade {

    /** Whether the upgrade slots of this machine take the item (Voltex's machine blocks are in {@code block.ModBlocks}). */
    boolean worksIn(Block machine);

    /**
     * What one stack in the slots gives the machine, called for every such stack each time the snapshot is taken (also
     * on the client for the window). Once per stack, not per item: read {@code stack.getCount()} for a stack that adds up.
     */
    default void apply(ItemStack stack, UpgradeEffects effects) {}

    /** Called on the machine's server tick for every stack in its slots, after the snapshot; for an effect of its own. */
    default void tick(ItemStack stack, ServerLevel level, BlockPos pos, BlockEntity machine) {}
}
