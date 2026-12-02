package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity;
import com.jykito.industrialcore.item.custom.MagnetCoilItem;
import com.jykito.industrialcore.multiblock.ElectromagnetPieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.PieceShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The frame of the formed electromagnet: a place of {@link LateMachines#ELECTROMAGNET} with its piece of the model, as
 * {@link CryoFrameBlock} is for the cryo chamber. The parts past the places are pieces only the core's renderer draws.
 * It stands for the structural block (its name, pick block and the block it turns back into), but in the two F places
 * of the coil holders for the coil holder (pick block, turning back, its loot table by part); it has no block entity, so
 * the wrench leaves it alone.
 * <p>
 * On a holder's piece the coil goes in and out as on the holder of the old magnet: a click with a coil puts it into the
 * empty coil slot of the core, sneaking with an empty hand takes it out into the inventory. Anywhere else, and on a
 * holder with an empty hand, the frame opens the core's window like every frame.
 */
public class ElectromagnetFrameBlock extends LateFrameBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, ElectromagnetPieces.PARTS - 1);
    private static final PieceShapes.Cache SHAPES = new PieceShapes.Cache(ElectromagnetPieces.SHAPES);

    public ElectromagnetFrameBlock(Properties props) {
        super(props);
    }

    @Override
    protected IntegerProperty part() { return PART; }

    @Override
    public LateMultiblockPattern pattern() { return LateMachines.ELECTROMAGNET; }

    @Override
    protected Block coreBlock() { return ModBlocks.ELECTROMAGNET_CORE.get(); }

    @Override
    protected VoxelShape shape(int part, Direction facing) { return SHAPES.get(part, facing); }

    /** Whether this frame is one of the two coil holders of the magnet. */
    private boolean holder(BlockState state) {
        int place = partOf(state);
        return place < pattern().places() && pattern().cellAt(place) == LateMultiblockPattern.Cell.FIXED;
    }

    @Nullable
    private ElectromagnetCoreBlockEntity magnet(Level level, BlockPos pos, BlockState state) {
        BlockPos c = core(level, pos, state);
        return c != null && level.getBlockEntity(c) instanceof ElectromagnetCoreBlockEntity be ? be : null;
    }

    /**
     * A coil on a holder goes into the core's empty coil slot (one item); sneaking with an empty main hand on a holder
     * takes the coil out into the inventory; anything else acts as on any frame (an empty main hand opens the core's
     * window, an item in hand does its own thing).
     */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getItem() instanceof MagnetCoilItem && holder(state)) {
            ElectromagnetCoreBlockEntity core = magnet(level, pos, state);
            if (core == null) return super.use(state, level, pos, player, hand, hit);
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (core.getCoilTier() == 0 && core.installCoil(stack)) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.CONSUME;
        }
        if (hand == InteractionHand.MAIN_HAND && stack.isEmpty() && player.isShiftKeyDown() && holder(state)) {
            ElectromagnetCoreBlockEntity core = magnet(level, pos, state);
            if (core == null) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            ItemStack removed = core.removeCoil();
            if (removed.isEmpty()) return InteractionResult.CONSUME;
            if (!player.getInventory().add(removed)) player.drop(removed, false);
            return InteractionResult.SUCCESS;
        }
        return super.use(state, level, pos, player, hand, hit);
    }
}
