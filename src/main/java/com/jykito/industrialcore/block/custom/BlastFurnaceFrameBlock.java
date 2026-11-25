package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.BlastFurnacePieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed Industrial Blast Furnace: a place of {@link LateMachines#BLAST_FURNACE} with its piece of the
 * model, as {@link MaceratorFrameBlock} is for the crusher. The parts past the places are pieces only the core's
 * renderer draws. A tier two machine: the casing it stands for (its name, pick block and the block it turns back into)
 * is the advanced casing, from the pattern; its loot table drops the advanced casing too.
 */
public class BlastFurnaceFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, BlastFurnacePieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(BlastFurnacePieces.SHAPES);

    public BlastFurnaceFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.BLAST_FURNACE; }

    @Override
    protected Block coreBlock() { return ModBlocks.MULTIBLOCK_BLAST_FURNACE.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }
}
