package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.MaceratorPieces;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed Industrial Crusher: a place of {@link LateMachines#MACERATOR} with its piece of the model.
 * The parts past the places are pieces only the core's renderer draws (a plinth cell with port recesses, a bay cell
 * without its floor); the world never holds them.
 */
public class MaceratorFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, MaceratorPieces.PARTS - 1);
    private static final VoxelShape[] SHAPES = new VoxelShape[MaceratorPieces.PARTS * 4];

    public MaceratorFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.MACERATOR; }

    @Override
    protected Block coreBlock() { return ModBlocks.MULTIBLOCK_MACERATOR.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) {
        int i = part * 4 + facing.get2DDataValue();
        VoxelShape s = SHAPES[i];
        if (s == null) SHAPES[i] = s = PieceShapes.parse(MaceratorPieces.SHAPES[part], facing);
        return s;
    }
}
