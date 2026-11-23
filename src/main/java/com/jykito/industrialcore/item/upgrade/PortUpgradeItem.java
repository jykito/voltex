package com.jykito.industrialcore.item.upgrade;
import net.minecraft.world.item.Item;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.compat.mekanism.ChemicalPorts;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Multiblock port upgrade: the same one for all ports, it raises their capacity.
 * Tier 0 = port without an upgrade, 1 = basic, 2 = advanced. All port numbers live here.
 */
public class PortUpgradeItem extends MachineUpgradeItem {

    private static final int[] SLOTS  = {9, 18, 27};
    /** Tanks of an input or output port; each holds its own fluid, {@link #fluid} mB each. */
    private static final int[] TANKS  = {1, 2, 4};
    private static final int[] FLUID  = {16_000, 64_000, 256_000};
    /**
     * Volume of one tank of a chemical port (with Mekanism), mB; the tank count is {@link #tanks}. The same numbers as
     * the fluid tanks: Mekanism measures chemicals in mB on the fluid scale (its rotary condensentrator turns 1 mB of
     * gas into 1 mB of fluid).
     */
    private static final long[] CHEMICAL = {16_000, 64_000, 256_000};
    private static final int[] ENERGY = {1_000_000, 10_000_000, 100_000_000};

    public static final int MAX_SLOTS = SLOTS[SLOTS.length - 1];
    public static final int MAX_TANKS = TANKS[TANKS.length - 1];

    private final int tier;

    public PortUpgradeItem(int tier, Properties props) {
        super(props.stacksTo(1));
        this.tier = tier;
    }

    public static int tierOf(ItemStack stack) {
        return stack.getItem() instanceof PortUpgradeItem u ? u.tier : 0;
    }

    public static int slots(int tier)  { return SLOTS[tier]; }
    public static int tanks(int tier)  { return TANKS[tier]; }
    /** Volume of one tank. */
    public static int fluid(int tier)  { return FLUID[tier]; }
    /** Volume of one chemical tank, mB. */
    public static long chemical(int tier) { return CHEMICAL[tier]; }
    public static int energy(int tier) { return ENERGY[tier]; }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.industrial_core.port_upgrade.slots", slots(tier)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.industrial_core.port_upgrade.tanks", tanks(tier), num(fluid(tier))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.industrial_core.port_upgrade.energy", num(energy(tier))).withStyle(ChatFormatting.GRAY));
        List<DeferredHolder<Block, Block>> targets = new ArrayList<>(List.of(
                ModBlocks.MULTIBLOCK_INPUT_PORT, ModBlocks.MULTIBLOCK_OUTPUT_PORT, ModBlocks.MULTIBLOCK_ENERGY_PORT));
        targets.addAll(ChemicalPorts.blocks());   // empty without Mekanism
        UpgradeTargets.append(tooltip, targets);
    }

    private static String num(int v) {
        return String.format(Locale.ROOT, "%,d", v).replace(',', ' ');
    }
}
