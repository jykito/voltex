package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.api.solar.SolarPanelRegistry;
import com.jykito.industrialcore.block.entity.ModBlockEntities;
import com.jykito.industrialcore.block.entity.SolarPanelBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A solar panel from {@link SolarPanelRegistry} (an add-on or a pack script), made by {@link CustomSolarPanels}. Output,
 * buffer and sky rule come from its definition; everything else (window, ticking, the Panel Combiner) is the shared panel
 * code. It needs no tool tag or loot table: it breaks by hand and drops itself.
 */
public class CustomSolarPanelBlock extends BaseSolarPanel {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; each block holds its own definition, so unit is exact. */
    @Override
    protected MapCodec<? extends CustomSolarPanelBlock> codec() { return MapCodec.unit(this); }

    private final SolarPanelRegistry.SolarPanelDefinition def;

    public CustomSolarPanelBlock(SolarPanelRegistry.SolarPanelDefinition def) {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL)
                .lightLevel(state -> state.getValue(LIT) ? 3 : 0));   // the glow of Voltex's own panels while they generate
        this.def = def;
    }

    @Override public int getDayOutput()    { return def.dayOutput(); }
    @Override public int getNightOutput()  { return def.nightOutput(); }
    @Override public int getBufferSize()   { return def.bufferSize(); }
    @Override public boolean requiresSky() { return def.requiresSky(); }

    /** The Voltex panel tier whose window it opens, 1 to 10. */
    public int windowTier() { return def.window(); }

    /** RGB over the top face, or -1. */
    public int tint() { return def.tint(); }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SolarPanelBlockEntity(ModBlockEntities.CUSTOM_SOLAR_PANEL_BE.get(), pos, state);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(this));
    }
}
