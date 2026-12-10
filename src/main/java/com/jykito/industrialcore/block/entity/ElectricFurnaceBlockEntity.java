package com.jykito.industrialcore.block.entity;

import com.jykito.industrialcore.block.ElectricFurnaceBlock;
import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.item.upgrade.MachineUpgrades;
import com.jykito.industrialcore.item.upgrade.UpgradeTargets;
import com.jykito.industrialcore.menu.ElectricFurnaceMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class ElectricFurnaceBlockEntity extends BlockEntity implements MenuProvider {

    private final MachineEnergy energyStorage = MachineEnergy.consumer(64000, 64000);
    private LazyOptional<IEnergyStorage> energyOptional = LazyOptional.empty();

    private final com.jykito.industrialcore.recipe.CachedRecipe<SmeltingRecipe> recipeCache =
            new com.jykito.industrialcore.recipe.CachedRecipe<>();

    private final ItemStackHandler itemHandler = new ItemStackHandler(6) {
        @Override
        protected void onContentsChanged(int slot) {
            recipeCache.markDirty();
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot == 0) return !(stack.getItem() instanceof com.jykito.industrialcore.item.upgrade.MachineUpgradeItem);
            if (slot >= 2 && slot <= 5) return UpgradeTargets.works(getBlockState().getBlock(), stack);
            return false;
        }
    };
    private LazyOptional<IItemHandler> itemOptional = LazyOptional.empty();

    private final net.minecraftforge.items.IItemHandlerModifiable automationHandler = new net.minecraftforge.items.IItemHandlerModifiable() {
        @Override public void setStackInSlot(int slot, @NotNull ItemStack stack) { itemHandler.setStackInSlot(slot, stack); }
        @Override public int getSlots() { return itemHandler.getSlots(); }
        @Override public @NotNull ItemStack getStackInSlot(int slot) { return itemHandler.getStackInSlot(slot); }
        @Override public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (slot != 0) return stack;
            return itemHandler.insertItem(slot, stack, simulate);
        }
        @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 1) return ItemStack.EMPTY;
            return itemHandler.extractItem(slot, amount, simulate);
        }
        @Override public int getSlotLimit(int slot) { return itemHandler.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return itemHandler.isItemValid(slot, stack); }
    };

    public int progress = 0;
    public int maxProgress = 100;
    // the vanilla cookingtime is not used: the electric furnace has its own time and usage (the industrial furnace uses them too)
    public static final int BASE_MAX_PROGRESS = 100;
    public static final int BASE_ENERGY_PER_TICK = 20;

    protected final ContainerData data;

    public ElectricFurnaceBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.ELECTRIC_FURNACE_BE.get(), pPos, pBlockState);
        this.data = new ContainerData() {
            @Override
            public int get(int pIndex) {
                return switch (pIndex) {
                    case 0 -> ElectricFurnaceBlockEntity.this.energyStorage.getEnergyStored() & 0xFFFF;
                    case 1 -> (ElectricFurnaceBlockEntity.this.energyStorage.getEnergyStored() >> 16) & 0xFFFF;
                    case 2 -> ElectricFurnaceBlockEntity.this.energyStorage.getMaxEnergyStored() & 0xFFFF;
                    case 3 -> (ElectricFurnaceBlockEntity.this.energyStorage.getMaxEnergyStored() >> 16) & 0xFFFF;
                    case 4 -> ElectricFurnaceBlockEntity.this.progress;
                    case 5 -> ElectricFurnaceBlockEntity.this.maxProgress;
                    default -> 0;
                };
            }
            @Override
            public void set(int pIndex, int pValue) {
                switch (pIndex) {
                    case 4 -> ElectricFurnaceBlockEntity.this.progress = pValue;
                    case 5 -> ElectricFurnaceBlockEntity.this.maxProgress = pValue;
                }
            }
            @Override
            public int getCount() { return 6; }
        };
    }

    public ItemStackHandler getItemHandler() { return itemHandler; }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrial_core.electric_furnace");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int pContainerId, Inventory pPlayerInventory, Player pPlayer) {
        return new ElectricFurnaceMenu(pContainerId, pPlayerInventory, this, this.data);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ElectricFurnaceBlockEntity entity) {
        if (level.isClientSide()) return;

        MachineUpgrades upg = MachineUpgrades.scan(entity.itemHandler, 2, 5);
        upg.tickAddons(level, pos, entity); // add-on upgrades (API 5): their own tick

        // Puller: pull items from a neighbour into the input slot (0)
        if (upg.itemPull() != null && MachineIO.pullItems(level, pos, upg.itemPull(), entity.itemHandler, 0)) entity.setChanged();

        entity.maxProgress = upg.scaleTime(BASE_MAX_PROGRESS);
        int energyCost     = upg.scaleEnergy(BASE_ENERGY_PER_TICK);

        boolean hasEnergy = entity.energyStorage.getEnergyStored() >= energyCost;
        boolean hasRecipe = entity.hasValidRecipe();

        if (hasEnergy && hasRecipe) {
            entity.progress++;
            entity.energyStorage.consumeEnergy(energyCost);
            setLit(entity, level, pos, state, true);

            if (entity.progress >= entity.maxProgress) {
                entity.craftItem(upg.parallel());
            }
        } else {
            entity.progress = 0;
            setLit(entity, level, pos, state, false);
        }

        // Pusher: push the finished item from the output slot (1) into a neighbour
        if (upg.itemPush() != null && MachineIO.pushItems(level, pos, upg.itemPush(), entity.itemHandler, 1)) entity.setChanged();
    }

    @Nullable
    private SmeltingRecipe currentRecipe() {
        return recipeCache.get(() -> {
            SimpleContainer inventory = new SimpleContainer(itemHandler.getSlots());
            for (int i = 0; i < itemHandler.getSlots(); i++)
                inventory.setItem(i, itemHandler.getStackInSlot(i));
            return level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, inventory, level).orElse(null);
        });
    }

    private boolean hasValidRecipe() {
        if (itemHandler.getStackInSlot(0).isEmpty()) return false;
        SmeltingRecipe recipe = currentRecipe();
        if (recipe != null) {
            ItemStack outputItem = itemHandler.getStackInSlot(1);
            ItemStack recipeResult = recipe.getResultItem(level.registryAccess());
            return outputItem.isEmpty() || (outputItem.getItem() == recipeResult.getItem() && outputItem.getCount() + recipeResult.getCount() <= outputItem.getMaxStackSize());
        }
        return false;
    }

    private void craftItem(int parallelCount) {
        SmeltingRecipe recipe = currentRecipe();
        if (recipe != null) {
            ItemStack result = recipe.getResultItem(level.registryAccess());
            int perCraftOut  = Math.max(1, result.getCount());

            ItemStack in  = itemHandler.getStackInSlot(0);
            ItemStack out = itemHandler.getStackInSlot(1);
            int inputAvail  = in.getCount();
            int outputSpace = (out.isEmpty() ? result.getMaxStackSize() : out.getMaxStackSize() - out.getCount()) / perCraftOut;
            int actual = Math.max(1, Math.min(parallelCount, Math.min(inputAvail, Math.max(0, outputSpace))));

            if (actual <= 0) { this.progress = 0; return; }

            ItemStack newIn = in.copy();
            newIn.shrink(actual);
            itemHandler.setStackInSlot(0, newIn.isEmpty() ? ItemStack.EMPTY : newIn);

            int newOutCount = (out.isEmpty() ? 0 : out.getCount()) + perCraftOut * actual;
            itemHandler.setStackInSlot(1, new ItemStack(result.getItem(), newOutCount));

            this.progress = 0;
            setChanged();
        }
    }

    private static void setLit(ElectricFurnaceBlockEntity entity, Level level, BlockPos pos, BlockState state, boolean isLit) {
        MachineLit.tick(entity, level, pos, state, ElectricFurnaceBlock.LIT, isLit);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) return energyOptional.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER) return itemOptional.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        energyOptional = LazyOptional.of(() -> energyStorage);

        itemOptional   = LazyOptional.of(() -> automationHandler);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyOptional.invalidate();
        itemOptional.invalidate();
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
