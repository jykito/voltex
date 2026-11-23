package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.ItemFluidPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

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
}
