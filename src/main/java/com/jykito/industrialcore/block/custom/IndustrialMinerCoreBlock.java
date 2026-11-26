package com.jykito.industrialcore.block.custom;
import com.mojang.serialization.MapCodec;
import com.jykito.industrialcore.block.BlockUse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;

import com.jykito.industrialcore.block.entity.IndustrialMinerCoreBlockEntity;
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
 * Industrial miner core: the controlling block of the industrial miner multiblock
 * ({@link com.jykito.industrialcore.multiblock.LateMachines#INDUSTRIAL_MINER}), at the foot of the front leg.
 * <p>
 * RMB opens the window once the miner is formed; before that it says what keeps it from forming (the first block out of
 * place, or the port kind it still lacks). Formed, the miner is drawn piece by piece, as the late machines are
 * ({@link LateFrameBlock}): FORMED (the late cores' own property) shows the core's piece of the model.
 */
public class IndustrialMinerCoreBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends IndustrialMinerCoreBlock> codec() { return MapCodec.unit(this); }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The miner is formed and drawn piece by piece: the blockstate shows the core's own piece of the model. */
    public static final BooleanProperty FORMED = LateMachineCoreBlock.FORMED;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public IndustrialMinerCoreBlock(BlockBehaviour.Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FORMED, false).setValue(LIT, false));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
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
        return new IndustrialMinerCoreBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlockEntities.INDUSTRIAL_MINER_CORE_BE.get(),
                (lvl, pos, st, be) -> be.tick(lvl, pos, st));
    }

    /** Formed: the window; not formed: what is in the way, so you do not hunt for it across the build. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BlockUse.toItemResult(use(state, level, pos, player, hand, hit));
    }

    /** Formerly Block.use (1.20.1); called from useItemOn for both hands, as before. */
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof IndustrialMinerCoreBlockEntity core)) return InteractionResult.PASS;
        // an unformed miner does not open its window: the first thing out of place says more
        MutableComponent miss = core.firstMismatch(level, pos, state);
        if (miss != null) {
            player.displayClientMessage(miss.withStyle(ChatFormatting.RED), false);
            return InteractionResult.CONSUME;
        }
        ((ServerPlayer) player).openMenu(core, pos);
        return InteractionResult.CONSUME;
    }

    /**
     * Broken core: its output and nanites fall out, and the miner's shell turns back into frames (the hidden ports show
     * again) before the entity goes.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && level.getBlockEntity(pos) instanceof IndustrialMinerCoreBlockEntity core) {
            var out = core.getOutput();
            for (int i = 0; i < out.getSlots(); i++) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), out.getStackInSlot(i));
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), core.getNanites().getStackInSlot(0));
            if (!level.isClientSide) core.dismantle(level);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
