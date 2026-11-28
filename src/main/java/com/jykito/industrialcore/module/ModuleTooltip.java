package com.jykito.industrialcore.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** One tooltip line on a suit piece or a drill listing its installed modules. */
public final class ModuleTooltip {
    private ModuleTooltip() {}

    public static void append(ItemStack host, List<Component> lines) {
        MutableComponent names = null;
        for (int i = 0; i < ModuleData.slotCount(host); i++) {
            ItemStack m = ModuleData.get(host, i);
            if (m.isEmpty()) continue;
            names = names == null ? m.getHoverName().copy() : names.append(", ").append(m.getHoverName());
        }
        if (names != null)
            lines.add(Component.translatable("tooltip.industrial_core.modules", names).withStyle(ChatFormatting.GRAY));
    }
}
