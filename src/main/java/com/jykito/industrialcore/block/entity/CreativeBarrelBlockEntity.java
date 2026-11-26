package com.jykito.industrialcore.block.entity;

import com.jykito.industrialcore.capability.Caps;
import com.jykito.industrialcore.item.ModDataComponents;
import com.jykito.industrialcore.item.custom.CreativeBarrelItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The creative barrel: one fluid without end. Anyone may drain as much as they ask for and it never runs dry.
 * Whatever is poured in is destroyed, of any fluid, and never changes the fluid it gives, so it is a void as well.
 * With no fluid set it gives nothing and still destroys what comes in.
 */
public class CreativeBarrelBlockEntity extends BlockEntity implements Caps.Provider {

    /** The fluid it gives, kept as one bucket of it (the amount means nothing); an empty stack means none. */
    private FluidStack fluid = FluidStack.EMPTY;
    private final IFluidHandler handler = new InfiniteTank();

    public CreativeBarrelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CREATIVE_BARREL_BE.get(), pos, state);
    }

    public FluidStack getFluid() { return fluid.copy(); }

    public IFluidHandler getHandler() { return handler; }

    /** Sets the fluid it gives (its kind and components; the amount is ignored); an empty stack clears it. */
    public void setFluid(FluidStack kind) {
        FluidStack next = kind.isEmpty() ? FluidStack.EMPTY : kind.copyWithAmount(FluidType.BUCKET_VOLUME);
        if (FluidStack.matches(next, fluid)) return;
        fluid = next;
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** The barrel as an item with its fluid on it, the same component the loot table copies. */
    public ItemStack toItem() {
        return CreativeBarrelItem.withFluid(new ItemStack(getBlockState().getBlock()), fluid);
    }

    /** Reads the fluid kind saved under {@code fluid}; any amount there reads as one bucket, so a hand-made tag works too. */
    public static FluidStack readFluid(HolderLookup.Provider registries, CompoundTag tag) {
        if (!tag.contains("id", Tag.TAG_STRING)) return FluidStack.EMPTY;
        CompoundTag copy = tag.copy();
        copy.putInt("amount", FluidType.BUCKET_VOLUME);
        return FluidStack.parseOptional(registries, copy);
    }

    @Override
    @SuppressWarnings("unchecked")
    @Nullable
    public <T> T getCap(BlockCapability<T, Direction> cap, @Nullable Direction side) {
        if (cap == Capabilities.FluidHandler.BLOCK) return (T) handler;
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!fluid.isEmpty()) tag.put("fluid", fluid.save(registries));
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fluid = tag.contains("fluid", Tag.TAG_COMPOUND) ? readFluid(registries, tag.getCompound("fluid")) : FluidStack.EMPTY;
    }

    /** The fluid travels with the dropped item (loot table copy_components, the wrench) and comes back on placement. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!fluid.isEmpty()) components.set(ModDataComponents.FLUID_CONTENT.get(), SimpleFluidContent.copyOf(fluid));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        SimpleFluidContent content = input.get(ModDataComponents.FLUID_CONTENT.get());
        if (content != null) setFluid(content.copy());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("fluid");
    }

    /** Always carries the fluid key, empty or not: an empty update tag is skipped, and the client would keep the old fluid. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("fluid", fluid.saveOptional(registries));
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
            return fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(Integer.MAX_VALUE);
        }

        @Override public int getTankCapacity(int tank) { return Integer.MAX_VALUE; }

        @Override public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return true; }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return resource.isEmpty() ? 0 : resource.getAmount();
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(resource, fluid)) return FluidStack.EMPTY;
            return resource.copy();
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0 || fluid.isEmpty()) return FluidStack.EMPTY;
            return fluid.copyWithAmount(maxDrain);
        }
    }
}
