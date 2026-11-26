package com.jykito.industrialcore.block.custom;
import com.mojang.serialization.MapCodec;

import com.jykito.industrialcore.block.entity.IndustrialMinerFrameBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Industrial miner frame: the block the industrial miner ({@link com.jykito.industrialcore.multiblock.LateMachines#INDUSTRIAL_MINER})
 * is built of.
 * <p>
 * It passes nothing to the core: the miner takes energy and drill fluid and gives its ores out through port blocks in
 * its plinth sockets. Formed, the core turns it into the miner's shell ({@link IndustrialMinerShellBlock}), which draws
 * its piece of the model; the frame itself always shows its own model. It used to hide itself (a {@code formed} state)
 * under the old miner's model, open the core's window and forward the core's energy, fluid and output; worlds that
 * still hold such frames load them as plain frames, since the state is gone.
 */
public class IndustrialMinerFrameBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends IndustrialMinerFrameBlock> codec() { return MapCodec.unit(this); }

    public IndustrialMinerFrameBlock(BlockBehaviour.Properties props) {
        super(props);
    }

    /** A block entity block is invisible by default; the frame shows its model. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** The entity holds nothing and does not tick (kept for old worlds and the wrench); the block has no ticker on purpose. */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IndustrialMinerFrameBlockEntity(pos, state);
    }
}
