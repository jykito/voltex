package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.IndustrialMinerPieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed industrial miner: a place of {@link LateMachines#INDUSTRIAL_MINER} with its piece of the model,
 * as {@link MinerFrameBlock} is for the miner. The parts past the places are pieces only the core's renderer draws.
 * It stands for the industrial miner frame (its name, pick block, the block it turns back into and its loot); it has no
 * block entity, so the wrench leaves it alone. The id is {@code industrial_miner_shell} because
 * {@code industrial_miner_frame} is the block the player builds the miner of.
 */
public class IndustrialMinerShellBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, IndustrialMinerPieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(IndustrialMinerPieces.SHAPES);

    public IndustrialMinerShellBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.INDUSTRIAL_MINER; }

    @Override
    protected Block coreBlock() { return ModBlocks.INDUSTRIAL_MINER_CORE.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }
}
