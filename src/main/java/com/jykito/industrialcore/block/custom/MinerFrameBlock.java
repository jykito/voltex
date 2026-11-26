package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.MinerPieces;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed miner: a place of {@link LateMachines#MINER} with its piece of the model, as
 * {@link CryoFrameBlock} is for the cryo chamber. The parts past the places are pieces only the core's renderer draws.
 * It stands for the miner casing (its name, pick block, the block it turns back into and its loot); it has no block
 * entity, so the wrench leaves it alone.
 */
public class MinerFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, MinerPieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(MinerPieces.SHAPES);

    public MinerFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.MINER; }

    @Override
    protected Block coreBlock() { return ModBlocks.MINER_CORE.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }
}
