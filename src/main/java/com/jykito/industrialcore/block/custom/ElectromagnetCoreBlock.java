package com.jykito.industrialcore.block.custom;
import com.mojang.serialization.MapCodec;
import com.jykito.industrialcore.block.BlockUse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;

import com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity;
import com.jykito.industrialcore.block.entity.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Electromagnet core: the controlling block of the accelerator multiblock
 * ({@link com.jykito.industrialcore.multiblock.LateMachines#ELECTROMAGNET}), on the walkway in front of the podium.
 * <p>
 * RMB opens the accelerator window once the magnet is formed; before that it says what keeps it from forming (the
 * first block out of place, or the port kind it still lacks). Formed, the magnet is drawn piece by piece, as the late
 * machines are ({@link LateFrameBlock}): FORMED (the late cores' own property) shows the core's piece of the model, LIT
 * (the magnet works) runs its light and its coil.
 */
public class ElectromagnetCoreBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends ElectromagnetCoreBlock> codec() { return MapCodec.unit(this); }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The magnet is formed and drawn piece by piece: the blockstate shows the core's own piece of the model. */
    public static final BooleanProperty   FORMED = LateMachineCoreBlock.FORMED;
    /** The magnet works (a recipe runs): its light runs and its coil turns. */
    public static final BooleanProperty   LIT    = BlockStateProperties.LIT;

    public ElectromagnetCoreBlock(Properties props) {
        super(props);
        registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(FORMED, false).setValue(LIT, false));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED, LIT);
    }

    /** Formed or not, the core shows its model: unformed the plain core, formed its piece of the magnet. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ElectromagnetCoreBlockEntity(pos, state);
    }

    /**
     * Formed: the accelerator window; not formed: what is in the way, so you do not hunt for it across the build. An
     * unformed core lets an item in hand act on its own, as it always did: the structure wand completes the magnet, a
     * block is placed against the core.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.getValue(FORMED) && !heldItem.isEmpty()) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return BlockUse.toItemResult(use(state, level, pos, player, hand, hit));
    }

    /** Formerly Block.use (1.20.1); called from useItemOn for both hands, as before. */
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof ElectromagnetCoreBlockEntity mag)) return InteractionResult.PASS;
        // an unformed magnet does not open its window: the first thing out of place says more
        MutableComponent miss = mag.firstMismatch(level, pos, state);
        if (miss != null) {
            player.displayClientMessage(miss.withStyle(ChatFormatting.RED), false);
            return InteractionResult.CONSUME;
        }
        ((net.minecraft.server.level.ServerPlayer) player).openMenu(mag, pos);
        return InteractionResult.CONSUME;
    }

    // ── Redstone output: a comparator reads the resonance error (7 = on target, >7 overshoot, <7 undershoot) ──
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return state.getValue(FORMED);
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ElectromagnetCoreBlockEntity be ? be.getComparatorSignal() : 0;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            // client tick: sound and spin-up only (hum, column passes, powerup)
            return createTickerHelper(type, ModBlockEntities.ELECTROMAGNET_CORE_BE.get(),
                    (lvl, pos, st, be) -> ((ElectromagnetCoreBlockEntity) be).clientTick(lvl, pos, st));
        }
        return createTickerHelper(type, ModBlockEntities.ELECTROMAGNET_CORE_BE.get(),
                (lvl, pos, st, be) -> ((ElectromagnetCoreBlockEntity) be).tick(lvl, pos, st));
    }

    /** Broken core: the magnet's frames turn back into structural blocks and coil holders, the hidden ports show again. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ElectromagnetCoreBlockEntity mag) {
            mag.dropContents();   // the slots fall out instead of being lost
            mag.dismantle(level);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
