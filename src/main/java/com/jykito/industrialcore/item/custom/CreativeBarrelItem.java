package com.jykito.industrialcore.item.custom;

import com.jykito.industrialcore.block.entity.CreativeBarrelBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The creative barrel as an item. Its fluid rides in {@code BlockEntityTag.fluid}, the same place the loot table
 * copies it to, so a placed barrel gives the fluid its item had and a broken one keeps it.
 */
public class CreativeBarrelItem extends BlockItem {

    public CreativeBarrelItem(Block block, Properties props) {
        super(block, props);
    }

    /** The fluid on a creative barrel item, or an empty stack. */
    public static FluidStack getFluid(ItemStack stack) {
        CompoundTag be = getBlockEntityData(stack);
        return be != null && be.contains("fluid", Tag.TAG_COMPOUND)
                ? CreativeBarrelBlockEntity.readFluid(be.getCompound("fluid")) : FluidStack.EMPTY;
    }

    /**
     * Puts the fluid on the stack, one bucket of it as the block entity saves it, so items from the creative tab,
     * the loot table and the wrench stack together. An empty fluid leaves the stack plain.
     */
    public static ItemStack withFluid(ItemStack stack, FluidStack fluid) {
        if (fluid.isEmpty()) return stack;
        stack.getOrCreateTagElement("BlockEntityTag")
                .put("fluid", new FluidStack(fluid, FluidType.BUCKET_VOLUME).writeToNBT(new CompoundTag()));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FluidStack fluid = getFluid(stack);
        tooltip.add(fluid.isEmpty()
                ? Component.translatable("tooltip.industrial_core.creative_barrel_none").withStyle(ChatFormatting.GRAY)
                : Component.translatable("tooltip.industrial_core.creative_barrel_fluid", fluid.getDisplayName()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.industrial_core.creative_barrel_void").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.industrial_core.creative_barrel_hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
