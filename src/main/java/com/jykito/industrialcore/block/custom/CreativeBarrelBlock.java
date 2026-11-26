package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.block.entity.CreativeBarrelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

/**
 * Creative barrel: the tier-3 barrel's body, one fluid without end (see {@link CreativeBarrelBlockEntity}).
 * Right-click with a container of fluid picks that fluid (the container keeps it), an empty container is filled,
 * sneak + right-click with an empty hand clears the fluid. No recipe: it comes from the creative tab.
 */
public class CreativeBarrelBlock extends BaseEntityBlock {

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
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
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
            player.displayClientMessage(Component.translatable("message.industrial_core.creative_barrel_set", contained.getDisplayName()), true);
            return InteractionResult.CONSUME;
        }

        // an empty container is filled; in creative it stays in hand and a filled one is added, as with vanilla buckets
        if (!barrel.getFluid().isEmpty() && held.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).isPresent()) {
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
                : Component.translatable("tooltip.industrial_core.creative_barrel_fluid", fluid.getDisplayName());
    }

    /** In creative a broken block drops nothing; a barrel with a fluid set still drops itself, as a filled shulker box does. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.isCreative()
                && level.getBlockEntity(pos) instanceof CreativeBarrelBlockEntity barrel && !barrel.getFluid().isEmpty()) {
            ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, barrel.toItem());
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Pick-block gives the barrel with its fluid. */
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof CreativeBarrelBlockEntity barrel ? barrel.toItem() : super.getCloneItemStack(level, pos, state);
    }
}
