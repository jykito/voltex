package com.jykito.industrialcore.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A drill module board: one kind and level of {@link DrillModule}. */
public class DrillModuleItem extends Item {

    public final DrillModule kind;
    public final int level;

    public DrillModuleItem(DrillModule kind, int level, Properties props) {
        super(props);
        this.kind = kind;
        this.level = level;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag flag) {
        String key = "tooltip.industrial_core.drill_module." + kind.id;
        Component line = switch (kind) {
            case FORTUNE, EFFICIENCY -> Component.translatable(key, Component.translatable("enchantment.level." + level));
            case ENERGY_SAVING -> Component.translatable(key, level * DrillModule.ENERGY_SAVING_PER_LEVEL);
            default -> Component.translatable(key);
        };
        tooltip.add(line.copy().withStyle(ChatFormatting.GRAY));
        if (kind == DrillModule.EFFICIENCY && level >= 5)
            tooltip.add(Component.translatable("tooltip.industrial_core.drill_module.efficiency_instant").withStyle(ChatFormatting.GRAY));
    }
}
