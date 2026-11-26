package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Casing inside a formed late machine that is drawn piece by piece ({@link LateMultiblockPattern#framed}), after the
 * frame block of the add-on Voltex:Nuclear. The core turns its casing into these when the machine forms and back when it
 * comes apart; the player never holds one. The part is the cell's place in the schema (its piece of the model and the
 * way to the core), FACING the machine's.
 * <p>
 * To the player it is the block it stands for ({@link LateMultiblockPattern#standsFor}: the casing, or the machine's
 * fixed block in an F cell): the casing's name, that block from a middle click and dropped when broken (its loot
 * table). Its shape is its piece, so nothing invisible is in the way, and it hides no faces of its neighbours. Broken,
 * or a neighbour changed (a port or an upgrade pulled out gives no word of its own), it asks the core for a check; a
 * frame whose core is gone turns back into what it stands for. A click with an empty hand opens the core's window; with
 * an item in hand the item does its own thing (a block is placed against the machine).
 * <p>
 * The core is the late machine core or another core on the same pipeline (the cryo chamber's): a {@link FramedCore}
 * block entity that is a {@link MenuProvider}.
 */
public abstract class LateFrameBlock extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** The block entity of a core whose machine is drawn piece by piece: its frames ask it for a check. */
    public interface FramedCore {
        /** Look at the structure on the next tick: a block of the machine changed. */
        void requestCheck();
    }

    protected LateFrameBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(part(), 0).setValue(FACING, Direction.SOUTH));
    }

    /** The place property; a static of the subclass, so it is there when the state definition is built. */
    protected abstract IntegerProperty part();

    /** The schema of the machine this frame belongs to. */
    public abstract LateMultiblockPattern pattern();

    /** The core block of that machine. */
    protected abstract Block coreBlock();

    /** The shape of the piece in {@code part} of a machine facing {@code facing}. */
    protected abstract VoxelShape shape(int part, Direction facing);

    @Override
    protected abstract MapCodec<? extends LateFrameBlock> codec();

    public int partOf(BlockState state) { return state.getValue(part()); }

    /** The frame for a place of a machine facing {@code facing}. */
    public BlockState placed(int place, Direction facing) {
        return defaultBlockState().setValue(part(), place).setValue(FACING, facing);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(part(), FACING);
    }

    /** Where this frame's core stands, if it is still there: a core of this machine, facing the same way. */
    @Nullable
    public BlockPos core(BlockGetter level, BlockPos pos, BlockState state) {
        int place = partOf(state);
        if (place >= pattern().places()) return null;
        Direction facing = state.getValue(FACING);
        BlockPos c = pattern().coreOf(pos, facing, place);
        BlockState cs = level.getBlockState(c);
        return cs.is(coreBlock()) && cs.getValue(LateMachineCoreBlock.FACING) == facing ? c : null;
    }

    private void requestCheck(Level level, BlockPos pos, BlockState state) {
        BlockPos c = core(level, pos, state);
        if (c != null && level.getBlockEntity(c) instanceof FramedCore be) be.requestCheck();
    }

    /** The block this frame stands for in its place: the casing, or the machine's fixed block in an F cell. */
    public Block standsFor(BlockState state) {
        return pattern().standsFor(partOf(state));
    }

    /** Its piece cut to its cell: the aim and the feet go by the model, not by the block. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(partOf(state), state.getValue(FACING));
    }

    /** A piece does not fill its block, so it must not hide the faces of its neighbours. */
    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    /** The casing's name, so tooltips and Jade show what the player put there. */
    @Override
    public String getDescriptionId() {
        return pattern().casingBlock().getDescriptionId();
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(standsFor(state));
    }

    /** With an item in hand the item acts (placing a block against the machine), not the core's window. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos c = core(level, pos, state);
        if (c == null) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(c) instanceof MenuProvider be)
            ((ServerPlayer) player).openMenu(be, c);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Taken out by anything but the core turning it back into what it stands for: the machine comes apart. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!level.isClientSide && !newState.is(this) && !newState.is(standsFor(state))) requestCheck(level, pos, state);
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide) {
            if (core(level, pos, state) == null) level.setBlock(pos, casingState(level, pos, partOf(state)), Block.UPDATE_ALL);
            else requestCheck(level, pos, state);
        }
        super.neighborChanged(state, level, pos, block, from, moving);
    }

    /**
     * The block that stands in {@code place} again ({@link LateMultiblockPattern#standsFor}: the casing, or the fixed
     * block), its state worked out from its neighbours as if placed by hand.
     */
    public BlockState casingState(Level level, BlockPos pos, int place) {
        return Block.updateFromNeighbourShapes(pattern().standsFor(place).defaultBlockState(), level, pos);
    }
}
