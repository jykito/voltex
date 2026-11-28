package com.jykito.industrialcore.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A power suit module board. What it does is in {@link ArmorModule} and {@link ArmorModuleEvents}. */
public class ArmorModuleItem extends Item {

    public final ArmorModule type;

    public ArmorModuleItem(ArmorModule type, Properties props) {
        super(props);
        this.type = type;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.industrial_core.armor_module." + type.id).withStyle(ChatFormatting.GRAY));
    }
}
