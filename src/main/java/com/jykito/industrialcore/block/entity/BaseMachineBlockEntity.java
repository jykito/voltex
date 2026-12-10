package com.jykito.industrialcore.block.entity;

import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.item.upgrade.MachineUpgradeItem;
import com.jykito.industrialcore.item.upgrade.MachineUpgrades;
import com.jykito.industrialcore.item.upgrade.UpgradeTargets;
import com.jykito.industrialcore.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class BaseMachineBlockEntity extends BlockEntity implements MenuProvider {

    private static volatile int recipeGeneration = 0;
    public static void markAllRecipesDirty() { recipeGeneration++; }

    @Nullable private MachineRecipe cachedRecipe = null;
    private boolean recipeDirty = true;
    private int myRecipeGeneration = -1;
    /** ticks without a recipe; at CachedRecipe.RESCAN_TICKS the input is looked at again (a shift-click grows it silently) */
    private int recipeIdle = 0;

    protected final ItemStackHandler itemHandler = new ItemStackHandler(6) {
        @Override
        protected void onContentsChanged(int slot) {
            if (slot == 0) recipeDirty = true;
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot == 0) return !(stack.getItem() instanceof MachineUpgradeItem);
            if (slot >= 2 && slot <= 5) return UpgradeTargets.works(getBlockState().getBlock(), stack);
            return false;
        }
    };

    private final IItemHandlerModifiable automationHandler = new IItemHandlerModifiable() {
        @Override public void setStackInSlot(int slot, @NotNull ItemStack stack) { itemHandler.setStackInSlot(slot, stack); }
        @Override public int getSlots() { return itemHandler.getSlots(); }
        @Override public @NotNull ItemStack getStackInSlot(int slot) { return itemHandler.getStackInSlot(slot); }
        @Override public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (slot >= 2 && slot <= 5) return stack;
            return itemHandler.insertItem(slot, stack, simulate);
        }
        @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot == 0) return ItemStack.EMPTY;
            if (slot >= 2 && slot <= 5) return ItemStack.EMPTY;
            return itemHandler.extractItem(slot, amount, simulate);
        }
        @Override public int getSlotLimit(int slot) { return itemHandler.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return itemHandler.isItemValid(slot, stack); }
    };

    // intake = buffer: the input cap limited nothing (recipe usage is an order of magnitude lower),
    // it only slowed refilling after idling. Same as the electric furnace.
    protected final MachineEnergy energyStorage = MachineEnergy.consumer(64000, 64000);
    private LazyOptional<IItemHandler> lazyItemHandler = LazyOptional.empty();
    private LazyOptional<IEnergyStorage> lazyEnergyHandler = LazyOptional.empty();

    protected int progress = 0;
    protected int maxProgress = 200;
    protected int energyCostPerTick = 50;

    public final ContainerData baseData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> energyStorage.getEnergyStored() & 0xFFFF;
                case 1 -> (energyStorage.getEnergyStored() >> 16) & 0xFFFF;
                case 2 -> energyStorage.getMaxEnergyStored() & 0xFFFF;
                case 3 -> (energyStorage.getMaxEnergyStored() >> 16) & 0xFFFF;
                case 4 -> progress;
                case 5 -> maxProgress;
                default -> 0;
            };
        }
        @Override
        public void set(int index, int value) {
            switch (index) {
                case 4 -> progress = value;
                case 5 -> maxProgress = value;
            }
        }
        @Override
        public int getCount() { return 6; }
    };

    public BaseMachineBlockEntity(BlockEntityType<?> pType, BlockPos pPos, BlockState pBlockState) {
        super(pType, pPos, pBlockState);
    }

    protected abstract RecipeType<MachineRecipe> getRecipeType();

    public ItemStackHandler getItemHandler() { return itemHandler; }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;

        MachineUpgrades upg = MachineUpgrades.scan(itemHandler, 2, 5);
        upg.tickAddons(level, pos, this); // add-on upgrades (API 5): their own tick

        if (upg.itemPull() != null && MachineIO.pullItems(level, pos, upg.itemPull(), itemHandler, 0)) setChanged();

        boolean hasChanges = false;
        boolean isWorking  = false;

        if (recipeDirty || myRecipeGeneration != recipeGeneration
                || (cachedRecipe == null && ++recipeIdle >= com.jykito.industrialcore.recipe.CachedRecipe.RESCAN_TICKS)) {
            recipeIdle = 0;
            SimpleContainer inventory = new SimpleContainer(itemHandler.getSlots());
            for (int i = 0; i < itemHandler.getSlots(); i++)
                inventory.setItem(i, itemHandler.getStackInSlot(i));
            cachedRecipe = level.getRecipeManager()
                    .getRecipeFor(getRecipeType(), inventory, level)
                    .orElse(null);
            recipeDirty = false;
            myRecipeGeneration = recipeGeneration;
        }

        if (cachedRecipe != null) {
            MachineRecipe r = cachedRecipe;
            ItemStack result = r.getResultItem(level.registryAccess());

            int inputAvail   = itemHandler.getStackInSlot(0).getCount() / r.getInputCount();
            int outputSpace  = result.getMaxStackSize() - itemHandler.getStackInSlot(1).getCount();
            int actualParallel = Math.max(1, Math.min(upg.parallel(),
                    Math.min(inputAvail, outputSpace / Math.max(1, result.getCount()))));

            if (canInsertItemIntoOutputSlot(result)
                    && canInsertAmountIntoOutputSlot(result.getCount() * actualParallel)) {

                // Time comes from the recipe as is, only upgrades multiply it. The old 0.7 (a global
                // "-30% time") was moved straight into the json of the crushing/compressing/extracting/
                // rolling/extruding recipes, otherwise JEI showed the time from the file while the machine ran faster.
                this.maxProgress       = upg.scaleTime(r.getProcessingTime());
                this.energyCostPerTick = upg.scaleEnergy(r.getEnergyCost());

                if (energyStorage.getEnergyStored() >= energyCostPerTick) {
                    energyStorage.consumeEnergy(energyCostPerTick);
                    progress++;
                    hasChanges = true;
                    isWorking  = true;

                    if (progress >= maxProgress) {
                        craftItem(r, actualParallel);
                        hasChanges = true;
                    }
                }
            } else if (progress > 0) {
                progress = 0;
                hasChanges = true;
            }
        } else {
            if (progress > 0) {
                progress = 0;
                hasChanges = true;
            }
        }

        if (upg.itemPush() != null && MachineIO.pushItems(level, pos, upg.itemPush(), itemHandler, 1)) setChanged();

        MachineLit.tick(this, level, pos, state, BlockStateProperties.LIT, isWorking);

        if (hasChanges) setChanged();
    }

    private void craftItem(MachineRecipe recipe, int parallelCount) {
        ItemStack result = recipe.getResultItem(level.registryAccess());

        ItemStack input = itemHandler.getStackInSlot(0).copy();
        input.shrink(recipe.getInputCount() * parallelCount);
        itemHandler.setStackInSlot(0, input.isEmpty() ? ItemStack.EMPTY : input);

        int newOut = itemHandler.getStackInSlot(1).getCount() + result.getCount() * parallelCount;
        itemHandler.setStackInSlot(1, new ItemStack(result.getItem(), newOut));
        progress = 0;
    }

    private boolean canInsertItemIntoOutputSlot(ItemStack output) {
        ItemStack out = itemHandler.getStackInSlot(1);
        return out.isEmpty() || out.getItem() == output.getItem();
    }

    private boolean canInsertAmountIntoOutputSlot(int amount) {
        ItemStack out = itemHandler.getStackInSlot(1);
        return out.getMaxStackSize() >= out.getCount() + amount;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY)       return lazyEnergyHandler.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER) return lazyItemHandler.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        lazyItemHandler   = LazyOptional.of(() -> automationHandler);
        lazyEnergyHandler = LazyOptional.of(() -> energyStorage);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        lazyItemHandler.invalidate();
        lazyEnergyHandler.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.put("inventory", itemHandler.serializeNBT());
        tag.putInt("energy", energyStorage.getEnergyStored());
        tag.putInt("progress", progress);
        super.saveAdditional(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        itemHandler.deserializeNBT(tag.getCompound("inventory"));
        energyStorage.setEnergy(tag.getInt("energy"));
        progress = tag.getInt("progress");
    }
}
