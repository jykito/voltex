package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.ItemFluidPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Chemical input or output port of a late multiblock (with Mekanism). For a structure it is an input or output port like
 * any other ({@link #kind()}), but it carries Mekanism chemicals instead of items and fluids, so a late pattern takes it only
 * when it opts in ({@link #isChemical()}, {@code LateMultiblockPattern.acceptsChemicalPorts()}).
 */
public class ChemicalPortBlock extends MultiblockPortBlock {

    public ChemicalPortBlock(Kind kind, Properties props) {
        super(kind, props);
    }

    @Override public boolean isChemical() { return true; }

    @Nullable @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChemicalPortBlockEntity(pos, state);
    }

    /** The base port tick runs the auto-exchange; the chemical one lives in {@link ChemicalPortBlockEntity}. */
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ChemicalPortContent.CHEMICAL_PORT_BE.get(), ItemFluidPortBlockEntity::serverTick);
    }

    /**
     * The port drops itself without a loot table: Forge 1.20.1 has no load conditions for loot tables, and a table naming
     * this item would fail to load (with an error in the log) in every pack without Mekanism.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(this));
    }
}
