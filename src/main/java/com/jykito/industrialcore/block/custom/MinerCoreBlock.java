package com.jykito.industrialcore.block.custom;
import com.mojang.serialization.MapCodec;
import com.jykito.industrialcore.block.BlockUse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;

import com.jykito.industrialcore.block.entity.MinerCoreBlockEntity;
import com.jykito.industrialcore.block.entity.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Miner core: the controlling block of the miner multiblock ({@link com.jykito.industrialcore.multiblock.LateMachines#MINER}).
 * <p>
 * RMB opens the window once the miner is formed; before that it says what keeps it from forming (the first block out of
 * place, or the port kind it still lacks). Formed, the miner is drawn piece by piece, as the late machines are
 * ({@link LateFrameBlock}): FORMED (the late cores' own property) shows the core's piece of the model.
 */
public class MinerCoreBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends MinerCoreBlock> codec() { return MapCodec.unit(this); }
    public static final BooleanProperty   LIT    = BlockStateProperties.LIT;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The miner is formed and drawn piece by piece: the blockstate shows the core's own piece of the model. */
    public static final BooleanProperty   FORMED = LateMachineCoreBlock.FORMED;

    public MinerCoreBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(LIT, false).setValue(FACING, Direction.NORTH).setValue(FORMED, false));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORMED, LIT);
    }

    /** Formed or not, the core shows its model: unformed the plain core, formed its piece of the miner. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MinerCoreBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.MINER_CORE_BE.get(),
                (lvl, pos, st, be) -> ((MinerCoreBlockEntity) be).tick(lvl, pos, st));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BlockUse.toItemResult(use(state, level, pos, player, hand, hit));
    }

    /** Formerly Block.use (1.20.1); called from useItemOn for both hands, as before. */
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide()) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof MinerCoreBlockEntity core) {
                // an unformed miner does not open its window: the first thing out of place says more
                MutableComponent miss = core.firstMismatch(level, pos, state);
                if (miss != null) {
                    player.displayClientMessage(miss.withStyle(ChatFormatting.RED), false);
                    return InteractionResult.CONSUME;
                }
                ((ServerPlayer) player).openMenu(core, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /**
     * Broken core: its contents fall out, and the miner's frames turn back into casing (the hidden ports show again)
     * before the entity goes.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MinerCoreBlockEntity core) {
                net.neoforged.neoforge.items.ItemStackHandler inv = core.getItemHandler();
                for (int i = 0; i < inv.getSlots(); i++)
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), inv.getStackInSlot(i));
                net.neoforged.neoforge.items.ItemStackHandler out = core.getOutputHandler();
                for (int i = 0; i < out.getSlots(); i++)
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), out.getStackInSlot(i));

                if (!level.isClientSide) core.dismantle(level);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
