package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.jykito.industrialcore.multiblock.RollingMillPieces;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed Industrial Rolling Mill: a place of {@link LateMachines#ROLLING_MILL} with its piece of the
 * model, as {@link MaceratorFrameBlock} is for the crusher. The parts past the places are pieces only the core's
 * renderer draws.
 */
public class RollingMillFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, RollingMillPieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(RollingMillPieces.SHAPES);

    public RollingMillFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.ROLLING_MILL; }

    @Override
    protected Block coreBlock() { return ModBlocks.MULTIBLOCK_ROLLING_MILL.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }
}
