package com.jykito.industrialcore.item.custom;

import com.jykito.industrialcore.item.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

import java.util.List;

/**
 * The creative barrel as an item. Its fluid rides in the {@code industrial_core:fluid_content} component, the one
 * the loot table copies, so a placed barrel gives the fluid its item had and a broken one keeps it.
 */
public class CreativeBarrelItem extends BlockItem {

    public CreativeBarrelItem(Block block, Properties props) {
        super(block, props);
    }

    /** The fluid on a creative barrel item, or an empty stack. */
    public static FluidStack getFluid(ItemStack stack) {
        SimpleFluidContent content = stack.get(ModDataComponents.FLUID_CONTENT.get());
        return content == null ? FluidStack.EMPTY : content.copy();
    }

    /**
     * Puts the fluid on the stack, one bucket of it as the block entity keeps it, so items from the creative tab,
     * the loot table and the wrench stack together. An empty fluid leaves the stack plain.
     */
    public static ItemStack withFluid(ItemStack stack, FluidStack fluid) {
        if (!fluid.isEmpty())
            stack.set(ModDataComponents.FLUID_CONTENT.get(), SimpleFluidContent.copyOf(fluid.copyWithAmount(FluidType.BUCKET_VOLUME)));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        FluidStack fluid = getFluid(stack);
        tooltip.add(fluid.isEmpty()
                ? Component.translatable("tooltip.industrial_core.creative_barrel_none").withStyle(ChatFormatting.GRAY)
                : Component.translatable("tooltip.industrial_core.creative_barrel_fluid", fluid.getHoverName()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.industrial_core.creative_barrel_void").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.industrial_core.creative_barrel_hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
