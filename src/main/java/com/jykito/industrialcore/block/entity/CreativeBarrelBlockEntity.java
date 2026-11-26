package com.jykito.industrialcore.block.entity;

import com.jykito.industrialcore.item.custom.CreativeBarrelItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The creative barrel: one fluid without end. Anyone may drain as much as they ask for and it never runs dry.
 * Whatever is poured in is destroyed, of any fluid, and never changes the fluid it gives, so it is a void as well.
 * With no fluid set it gives nothing and still destroys what comes in.
 */
public class CreativeBarrelBlockEntity extends BlockEntity {

    /** The fluid it gives, kept as one bucket of it (the amount means nothing); an empty stack means none. */
    private FluidStack fluid = FluidStack.EMPTY;
    private final IFluidHandler handler = new InfiniteTank();
    private LazyOptional<IFluidHandler> lazyHandler = LazyOptional.empty();

    public CreativeBarrelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CREATIVE_BARREL_BE.get(), pos, state);
    }

    public FluidStack getFluid() { return fluid.copy(); }

    public IFluidHandler getHandler() { return handler; }

    /** Sets the fluid it gives (its kind and tag; the amount is ignored); an empty stack clears it. */
    public void setFluid(FluidStack kind) {
        FluidStack next = kind.isEmpty() ? FluidStack.EMPTY : new FluidStack(kind, FluidType.BUCKET_VOLUME);
        if (next.isFluidStackIdentical(fluid)) return;
        fluid = next;
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** The barrel as an item with its fluid on it, in the shape the loot table writes. */
    public ItemStack toItem() {
        return CreativeBarrelItem.withFluid(new ItemStack(getBlockState().getBlock()), fluid);
    }

    /** Reads the fluid kind saved under {@code fluid}; any amount there reads as one bucket, so a hand-made tag works too. */
    public static FluidStack readFluid(CompoundTag tag) {
        CompoundTag copy = tag.copy();
        copy.putInt("Amount", FluidType.BUCKET_VOLUME);
        return FluidStack.loadFluidStackFromNBT(copy);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) return lazyHandler.cast();
        return super.getCapability(cap, side);
    }

    @Override public void onLoad()         { super.onLoad();         lazyHandler = LazyOptional.of(() -> handler); }
    @Override public void invalidateCaps() { super.invalidateCaps(); lazyHandler.invalidate(); }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!fluid.isEmpty()) tag.put("fluid", fluid.writeToNBT(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        fluid = tag.contains("fluid", Tag.TAG_COMPOUND) ? readFluid(tag.getCompound("fluid")) : FluidStack.EMPTY;
    }

    /** Always carries the fluid key, empty or not: an empty update tag is never sent, and the client would keep the old fluid. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.put("fluid", fluid.writeToNBT(new CompoundTag()));
        return tag;
    }

    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    /**
     * One tank that is always full. Drains hand out exactly what was asked for (an int, so it never overflows) and leave
     * the barrel as it was; fills report everything taken and throw it away.
     */
    private final class InfiniteTank implements IFluidHandler {

        @Override public int getTanks() { return 1; }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return fluid.isEmpty() ? FluidStack.EMPTY : new FluidStack(fluid, Integer.MAX_VALUE);
        }

        @Override public int getTankCapacity(int tank) { return Integer.MAX_VALUE; }

        @Override public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return true; }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return resource.isEmpty() ? 0 : resource.getAmount();
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || fluid.isEmpty() || !resource.isFluidEqual(fluid)) return FluidStack.EMPTY;
            return resource.copy();
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0 || fluid.isEmpty()) return FluidStack.EMPTY;
            return new FluidStack(fluid, maxDrain);
        }
    }
}
