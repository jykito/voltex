package com.jykito.industrialcore.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Exchange between the machine and its neighbour on the side set by a directional upgrade
 * (item and fluid puller / pusher).
 * <p>
 * Items get the machine's internal handler, not the one exposed to pipes: the machine
 * puts into its inputs and takes from its outputs itself, automation restrictions do not apply to it.
 * The "can this go into the slot" check is done by the handler itself through isItemValid.
 */
public final class MachineIO {

    private MachineIO() {}

    /** The neighbour's capability on side {@code side}, facing us. */
    public static <T> LazyOptional<T> neighbor(Level level, BlockPos pos, Direction side, Capability<T> cap) {
        BlockEntity be = level.getBlockEntity(pos.relative(side));
        return be == null ? LazyOptional.empty() : be.getCapability(cap, side.getOpposite());
    }

    /**
     * Pull one stack of items: the first neighbour slot whose contents at least partly
     * fit into one of {@code targets} (checked in order). Up to 64 items per call.
     *
     * @return true if something was moved
     */
    public static boolean pullItems(Level level, BlockPos pos, Direction side, IItemHandler into, int... targets) {
        IItemHandler src = neighbor(level, pos, side, ForgeCapabilities.ITEM_HANDLER).orElse(null);
        if (src == null) return false;
        for (int i = 0; i < src.getSlots(); i++) {
            ItemStack sim = src.extractItem(i, 64, true);
            if (sim.isEmpty()) continue;
            for (int target : targets) {
                int accepted = sim.getCount() - into.insertItem(target, sim, true).getCount();
                if (accepted > 0) {
                    into.insertItem(target, src.extractItem(i, accepted, false), false);
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Push the contents of slots {@code slots} to the neighbour, as much as it accepts.
     *
     * @return true if something went out
     */
    public static boolean pushItems(Level level, BlockPos pos, Direction side, IItemHandlerModifiable from, int... slots) {
        IItemHandler dst = neighbor(level, pos, side, ForgeCapabilities.ITEM_HANDLER).orElse(null);
        if (dst == null) return false;
        boolean moved = false;
        for (int slot : slots) {
            ItemStack out = from.getStackInSlot(slot);
            if (out.isEmpty()) continue;
            ItemStack left = ItemHandlerHelper.insertItem(dst, out.copy(), false);
            if (left.getCount() < out.getCount()) {
                from.setStackInSlot(slot, left.isEmpty() ? ItemStack.EMPTY : left);
                moved = true;
            }
        }
        return moved;
    }

    /**
     * Top up the tanks from the neighbour, each as much as fits. Tanks are filled in order. Each tank asks
     * for a fluid it takes, by name: a neighbour holding several (an ME interface with water and lava)
     * would otherwise hand its first fluid to every tank, and a lava tank would never get any. A neighbour
     * that names nothing is asked for anything, as before.
     */
    public static void pullFluid(Level level, BlockPos pos, Direction side, FluidTank... into) {
        neighbor(level, pos, side, ForgeCapabilities.FLUID_HANDLER).ifPresent(src -> {
            for (FluidTank tank : into) {
                if (tank.getSpace() <= 0) continue;
                boolean named = false;
                for (int i = 0; i < src.getTanks() && tank.getSpace() > 0; i++) {
                    FluidStack there = src.getFluidInTank(i);
                    if (there.isEmpty() || !tank.isFluidValid(there)) continue;
                    named = true;
                    FluidUtil.tryFluidTransfer(tank, src, new FluidStack(there, tank.getSpace()), true);
                }
                if (!named && tank.getSpace() > 0) FluidUtil.tryFluidTransfer(tank, src, tank.getSpace(), true);
            }
        });
    }

    /** Drain the tank into the neighbour, as much as it accepts. */
    public static void pushFluid(Level level, BlockPos pos, Direction side, FluidTank from) {
        if (from.isEmpty()) return;
        neighbor(level, pos, side, ForgeCapabilities.FLUID_HANDLER).ifPresent(dst ->
                FluidUtil.tryFluidTransfer(dst, from, from.getFluidAmount(), true));
    }
}
