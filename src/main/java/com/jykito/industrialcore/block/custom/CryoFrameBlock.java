package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.multiblock.CryoPieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.PieceShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The frame of the formed cryo chamber: a place of {@link LateMachines#CRYO_CHAMBER} with its piece of the model, as
 * {@link MaceratorFrameBlock} is for the crusher. The parts past the places are pieces only the core's renderer draws.
 * It stands for the cryo casing (its name, pick block and the block it turns back into), but in the three F places at
 * the towers' feet for the refrigeration chamber (pick block, turning back, its loot table by part); it has no block
 * entity, so the wrench leaves it alone. Its id starts with {@code cryo}, so a formed chamber still counts as cold for
 * the evolution chamber next to it.
 */
public class CryoFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, CryoPieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(CryoPieces.SHAPES);

    public CryoFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends LateFrameBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.CRYO_CHAMBER; }

    @Override
    protected Block coreBlock() { return ModBlocks.CRYO_CORE.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }
}
