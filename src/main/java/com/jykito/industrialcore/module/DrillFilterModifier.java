package com.jykito.industrialcore.module;

import com.google.common.base.Suppliers;
import com.jykito.industrialcore.IndustrialCore;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

/**
 * The drill's filter module: drops whose item is on the filter list are deleted right when the block is mined. Applies
 * to any loot rolled with a drill as the tool (the industrial drill drops its 3x3 with the drill as the tool too).
 * Listed in data/forge/loot_modifiers/global_loot_modifiers.json.
 */
public class DrillFilterModifier extends LootModifier {

    public static final Supplier<Codec<DrillFilterModifier>> CODEC = Suppliers.memoize(() ->
            RecordCodecBuilder.create(inst -> codecStart(inst).apply(inst, DrillFilterModifier::new)));

    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, IndustrialCore.MODID);
    public static final RegistryObject<Codec<DrillFilterModifier>> DRILL_FILTER = SERIALIZERS.register("drill_filter", CODEC);

    public static void register(IEventBus modBus) { SERIALIZERS.register(modBus); }

    public DrillFilterModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        ItemStack tool = context.getParamOrNull(LootContextParams.TOOL);
        if (tool == null || !ModuleData.isDrill(tool) || loot.isEmpty()) return loot;
        loot.removeIf(s -> ModuleData.filtered(tool, s));
        return loot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
