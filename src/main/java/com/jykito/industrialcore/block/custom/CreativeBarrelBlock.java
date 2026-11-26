package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.BlockUse;
import com.jykito.industrialcore.block.entity.CreativeBarrelBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidActionResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

/**
 * Creative barrel: the tier-3 barrel's body, one fluid without end (see {@link CreativeBarrelBlockEntity}).
 * Right-click with a container of fluid picks that fluid (the container keeps it), an empty container is filled,
 * sneak + right-click with an empty hand clears the fluid. No recipe: it comes from the creative tab.
 */
public class CreativeBarrelBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends CreativeBarrelBlock> codec() { return MapCodec.unit(this); }

    public CreativeBarrelBlock(Properties props) {
        super(props);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CreativeBarrelBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BlockUse.toItemResult(use(level, pos, player, hand));
    }

    /** Formerly Block.use (1.20.1); called from useItemOn for both hands, the empty hand included. */
    private InteractionResult use(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof CreativeBarrelBlockEntity barrel)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);

        if (held.isEmpty()) {
            if (player.isShiftKeyDown()) {
                barrel.setFluid(FluidStack.EMPTY);
                player.displayClientMessage(Component.translatable("message.industrial_core.creative_barrel_cleared"), true);
            } else {
                player.displayClientMessage(describe(barrel.getFluid()), true);
            }
            return InteractionResult.CONSUME;
        }

        // a container with fluid picks the fluid; the container is not emptied
        FluidStack contained = FluidUtil.getFluidContained(held).orElse(FluidStack.EMPTY);
        if (!contained.isEmpty()) {
            barrel.setFluid(contained);
            player.displayClientMessage(Component.translatable("message.industrial_core.creative_barrel_set", contained.getHoverName()), true);
            return InteractionResult.CONSUME;
        }

        // an empty container is filled; in creative it stays in hand and a filled one is added, as with vanilla buckets
        if (!barrel.getFluid().isEmpty() && held.getCapability(Capabilities.FluidHandler.ITEM) != null) {
            FluidActionResult filled = FluidUtil.tryFillContainer(held, barrel.getHandler(), Integer.MAX_VALUE, player, true);
            if (filled.isSuccess()) {
                player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, filled.getResult()));
                return InteractionResult.CONSUME;
            }
        }

        player.displayClientMessage(describe(barrel.getFluid()), true);
        return InteractionResult.CONSUME;
    }

    private static Component describe(FluidStack fluid) {
        return fluid.isEmpty()
                ? Component.translatable("tooltip.industrial_core.creative_barrel_none")
                : Component.translatable("tooltip.industrial_core.creative_barrel_fluid", fluid.getHoverName());
    }

    /** In creative a broken block drops nothing; a barrel with a fluid set still drops itself, as a filled shulker box does. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.isCreative()
                && level.getBlockEntity(pos) instanceof CreativeBarrelBlockEntity barrel && !barrel.getFluid().isEmpty()) {
            ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, barrel.toItem());
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Pick-block gives the barrel with its fluid. */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof CreativeBarrelBlockEntity barrel ? barrel.toItem() : super.getCloneItemStack(level, pos, state);
    }
}
