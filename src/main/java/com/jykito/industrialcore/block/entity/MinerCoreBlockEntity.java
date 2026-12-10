package com.jykito.industrialcore.block.entity;
import com.jykito.industrialcore.item.upgrade.UpgradeTargets;
import com.jykito.industrialcore.api.MultiblockEnergyPort;
import net.minecraft.core.HolderLookup;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.block.custom.MinerCoreBlock;
import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.fluid.ModFluids;
import com.jykito.industrialcore.item.custom.MinerLensItem;
import com.jykito.industrialcore.item.upgrade.AcceleratorItem;
import com.jykito.industrialcore.item.upgrade.MachineUpgrades;
import com.jykito.industrialcore.item.upgrade.ParallelModuleItem;
import com.jykito.industrialcore.item.upgrade.AdvancedParallelModuleItem;
import com.jykito.industrialcore.menu.MinerCoreMenu;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Miner core: turns energy and drill fluid into ores from its lens' pool, a cycle at a time, faster and in parallel with
 * the upgrades in its four slots.
 *
 * <h2>Ports</h2>
 * The shape is {@link LateMachines#MINER}, checked by the shared late multiblock pattern and drawn piece by piece once
 * formed, like the late machines ({@link LateMultiblockPattern#syncFrame}). Everything goes in and out through the port
 * blocks in its plinth sockets; neither the core nor the casing exposes anything. Each tick of a formed miner: energy from
 * the energy ports into the core's buffer, drill fluid from the input ports into its tank, the output slots into the
 * output ports. The lens and the upgrades go in by hand, in the window, as before.
 */
public class MinerCoreBlockEntity extends BlockEntity implements MenuProvider, LateFrameBlock.FramedCore {

    public static final int BASE_PROGRESS   = 200;
    /** The basic miner stays below the industrial one: parallel modules count up to this, accelerators speed the
     *  cycle up to MIN_PROGRESS (five times) and no further (balance 2026-11-26). */
    public static final int MAX_PARALLEL    = 16;
    public static final int MIN_PROGRESS    = 40;
    public static final int ENERGY_PER_TICK = 1000;
    public static final int FLUID_PER_ORE   = 1000;
    public static final int ENERGY_CAPACITY = 100_000;
    // Base for running without a module: 8 ores. With parallel the tank grows by itself, see AdaptiveTank.
    public static final int FLUID_CAPACITY  = 8_000;
    private static final int CHECK_INTERVAL = 20;

    private final ItemStackHandler itemHandler = new ItemStackHandler(5) {
        @Override
        protected void onContentsChanged(int slot) { setChanged(); }
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return switch (slot) {
                case 0          -> stack.getItem() instanceof MinerLensItem;
                case 1, 2, 3, 4 -> UpgradeTargets.addon(getBlockState().getBlock(), stack)
                        || stack.getItem() instanceof AcceleratorItem
                        || stack.getItem() instanceof ParallelModuleItem
                        || stack.getItem() instanceof AdvancedParallelModuleItem;
                default         -> false;
            };
        }
    };

    private final ItemStackHandler outputHandler = new ItemStackHandler(8) {
        @Override
        protected void onContentsChanged(int slot) { setChanged(); }
    };

    private final MachineEnergy energyStorage = MachineEnergy.consumer(ENERGY_CAPACITY, 131_072);

    public final FluidTank fluidTank = new FluidTank(FLUID_CAPACITY) {
        @Override
        public boolean isFluidValid(FluidStack stack) {
            return stack.getFluid() == ModFluids.SOURCE_DRILL_FLUID.get();
        }
        @Override
        protected void onContentsChanged() {
            setChanged();
            if (level != null && !level.isClientSide())
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    };


    private int progress            = 0;
    private int maxProgress         = BASE_PROGRESS;
    private int structureValid      = 0;
    private boolean isStructureValid       = false;
    /** The last structure check (null until the first one after loading): whether formed, and where the ports stand. */
    @Nullable private LateMultiblockPattern.Result structure;
    private int checkTimer = 0;

    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0  -> energyStorage.getEnergyStored() & 0xFFFF;
                case 1  -> (energyStorage.getEnergyStored() >> 16) & 0xFFFF;
                case 2  -> energyStorage.getMaxEnergyStored() & 0xFFFF;
                case 3  -> (energyStorage.getMaxEnergyStored() >> 16) & 0xFFFF;
                case 4  -> fluidTank.getFluidAmount() & 0xFFFF;
                case 5  -> (fluidTank.getFluidAmount() >> 16) & 0xFFFF;
                case 6  -> fluidTank.getCapacity() & 0xFFFF;
                case 7  -> (fluidTank.getCapacity() >> 16) & 0xFFFF;
                case 8  -> progress;
                case 9  -> maxProgress;
                case 10 -> structureValid;
                default -> 0;
            };
        }
        @Override
        public void set(int index, int value) {
            switch (index) {
                case 8  -> progress       = value;
                case 9  -> maxProgress    = value;
                case 10 -> structureValid = value;
            }
        }
        @Override
        public int getCount() { return 11; }
    };

    public MinerCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINER_CORE_BE.get(), pos, state);
    }

    /** Look at the structure on the next tick: a frame block asks when a block of the miner changed. */
    @Override
    public void requestCheck() { checkTimer = CHECK_INTERVAL; }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide()) return;

        // the structure: on the first tick after loading (the ports must be known at once), then once a second or when
        // a frame asks; formed, the miner is drawn piece by piece (its frames), else it shows its blocks again
        if (structure == null || ++checkTimer >= CHECK_INTERVAL) {
            checkTimer = 0;
            structure = LateMachines.MINER.validate(level, pos, state.getValue(MinerCoreBlock.FACING));
            boolean nowFormed = structure.formed();
            if (nowFormed != isStructureValid) {
                isStructureValid = nowFormed;
                structureValid = nowFormed ? 1 : 0;
                setChanged();
            }
            state = LateMachines.MINER.syncFrame(level, pos, state, nowFormed);
        }

        MachineUpgrades upg = MachineUpgrades.scan(itemHandler, 1, 4);
        int parallel = Math.min(upg.parallel(), MAX_PARALLEL);
        if (AdaptiveTank.resize(fluidTank, FLUID_CAPACITY, parallel))
            level.sendBlockUpdated(pos, state, state, 3); // the tank gauge is computed from capacity, the client needs the new one
        // add-on upgrades (API 5): an endless fluid keeps the input tank full, then their own tick
        upg.keepFull(fluidTank);
        upg.tickAddons(level, pos, this);

        int effectiveMax = Math.max(MIN_PROGRESS, upg.scaleTime(BASE_PROGRESS));
        this.maxProgress = effectiveMax;
        // accelerators raise the draw a tick, as on every other machine; without it a faster cycle made each ore cheaper
        int energyPerTick = upg.scaleEnergy(ENERGY_PER_TICK);

        if (isStructureValid) pumpPorts(level);

        ItemStack lensStack = itemHandler.getStackInSlot(0);
        boolean canWork = isStructureValid
                && !lensStack.isEmpty()
                && lensStack.getItem() instanceof MinerLensItem
                && energyStorage.getEnergyStored() >= energyPerTick
                && !isOutputFull();

        boolean hasChanges = false;
        boolean working = false;
        if (canWork) {
            // parallel the energy covers this tick (not more than the module, not more than the stock)
            int energyParallel = Math.max(1, Math.min(parallel, energyStorage.getEnergyStored() / energyPerTick));
            energyStorage.consumeEnergy(energyParallel * energyPerTick);
            progress++;
            working = true;
            hasChanges = true;

            if (progress >= effectiveMax) {
                // at completion parallel is also limited by the fluid stock; we consume exactly what fit into the output
                int p = Math.min(energyParallel, fluidTank.getFluidAmount() / FLUID_PER_ORE);
                int produced = p >= 1 ? generateOre(level, (MinerLensItem) lensStack.getItem(), p) : 0;
                if (produced > 0) {
                    fluidTank.drain(produced * FLUID_PER_ORE, IFluidHandler.FluidAction.EXECUTE);
                    progress = 0;
                } else {
                    progress = effectiveMax;
                }
            }
        } else if (progress > 0) {
            progress = 0;
            hasChanges = true;
        }

        // LIT while working; the renderer turns the auger and runs the light from it
        if (state.getValue(MinerCoreBlock.LIT) != working) {
            level.setBlock(pos, state.setValue(MinerCoreBlock.LIT, working), 3);
        }

        if (hasChanges) setChanged();
    }

    private int generateOre(Level level, MinerLensItem lens, int max) {
        List<Item> pool = MinerLensItem.buildWeightedPool(lens.getLensType());
        if (pool.isEmpty()) return 0;
        int produced = 0;
        for (int n = 0; n < max; n++) {
            ItemStack ore = new ItemStack(pool.get(level.random.nextInt(pool.size())));
            for (int i = 0; i < outputHandler.getSlots() && !ore.isEmpty(); i++) {
                ore = outputHandler.insertItem(i, ore, false);
            }
            if (ore.isEmpty()) produced++;
            else break;  // output is full, stop splitting further
        }
        return produced;
    }

    private boolean isOutputFull() {
        for (int i = 0; i < outputHandler.getSlots(); i++) {
            ItemStack s = outputHandler.getStackInSlot(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    // ---- ports ----

    /**
     * The exchange with the ports of a formed miner, once a tick: energy into the core's buffer, drill fluid from the
     * input ports into the tank, the output slots into the output ports. Items in an input port stay there: the lens and
     * the upgrades go in by hand, as they always did.
     */
    private void pumpPorts(Level level) {
        if (structure == null) return;
        // energy: the core keeps its own buffer, the window shows it
        for (BlockPos p : structure.energy()) {
            int room = energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored();
            if (room <= 0) break;
            if (!(level.getBlockEntity(p) instanceof MultiblockEnergyPort port)) continue;
            int take = port.drawEnergy(room);
            if (take <= 0) continue;
            energyStorage.addEnergy(take);
            setChanged();
        }
        for (BlockPos p : structure.inputs()) {
            if (!(level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port)) continue;
            port.linkCore(worldPosition);   // the pattern port is labelled in the AE2 terminal with this miner's name
            if (port.acceptsFluids()) pullDrillFluid(port);
        }
        for (BlockPos p : structure.outputs()) {
            if (!(level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port)) continue;
            port.linkCore(worldPosition);
            if (port.acceptsItems()) pushOutput(port);
        }
    }

    /** Drill fluid from the tanks of an input port into the miner's tank (it takes nothing else). */
    private void pullDrillFluid(ItemFluidPortBlockEntity port) {
        for (FluidTank tank : port.tanks()) {
            if (tank.isEmpty() || !fluidTank.isFluidValid(tank.getFluid())) continue;
            int room = fluidTank.fill(tank.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
            if (room <= 0) return;
            fluidTank.fill(tank.drain(room, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** The output slots into an output port, each as much as fits. */
    private void pushOutput(ItemFluidPortBlockEntity port) {
        for (int slot = 0; slot < outputHandler.getSlots(); slot++) {
            ItemStack out = outputHandler.getStackInSlot(slot);
            if (out.isEmpty()) continue;
            int moved = out.getCount() - port.insertOutput(out.copy(), true).getCount();
            if (moved > 0) port.insertOutput(outputHandler.extractItem(slot, moved, false), false);
        }
    }

    /** The core is being broken: the miner's frames turn back into casing and the hidden ports show again. */
    public void dismantle(Level level) {
        LateMachines.MINER.syncFrame(level, worldPosition, getBlockState(), false);
    }

    /**
     * What keeps the miner from forming, as a chat line, or null if it is formed: the first block out of place
     * ("Missing: Miner Casing @ x, y, z"), else the kind of port it still lacks. A fresh check, not the last one of the tick.
     */
    @Nullable
    public MutableComponent firstMismatch(Level level, BlockPos pos, BlockState state) {
        LateMultiblockPattern.Result r = LateMachines.MINER.validate(level, pos, state.getValue(MinerCoreBlock.FACING));
        BlockPos at = r.at();
        return switch (r.problem()) {
            case NONE -> null;
            case WRONG_BLOCK -> Component.translatable("msg.industrial_core.miner.missing", Component.empty()
                    .append(ModBlocks.MINER_CASING.get().getName())
                    .append(" @ " + at.getX() + ", " + at.getY() + ", " + at.getZ()));
            case NO_INPUT -> Component.translatable("gui.industrial_core.late_core.no_input");
            case NO_OUTPUT -> Component.translatable("gui.industrial_core.late_core.no_output");
            case NO_ENERGY -> Component.translatable("gui.industrial_core.late_core.no_energy");
            case NO_HEAT -> Component.translatable("gui.industrial_core.late_core.no_heat");
            case CHEMICAL_PORT -> Component.translatable("gui.industrial_core.late_core.chemical_port", at.getX(), at.getY(), at.getZ());
            case DUPLICATE_UPGRADE -> Component.translatable("gui.industrial_core.late_core.duplicate_upgrade", at.getX(), at.getY(), at.getZ());
        };
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrial_core.miner_core");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MinerCoreMenu(id, inventory, this, data);
    }

    public ItemStackHandler getItemHandler()   { return itemHandler; }
    public ItemStackHandler getOutputHandler() { return outputHandler; }

    @Override
    public void onLoad() {
        super.onLoad();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("inventory", itemHandler.serializeNBT(registries));
        tag.put("output", outputHandler.serializeNBT(registries));
        tag.putInt("progress", progress);
        tag.putInt("energy", energyStorage.getEnergyStored());
        tag.put("fluidTank", fluidTank.writeToNBT(registries, new CompoundTag()));
        AdaptiveTank.save(tag, "fluidTankCapacity", fluidTank);
        tag.putBoolean("isStructureValid", isStructureValid);
        super.saveAdditional(tag, registries);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        itemHandler.deserializeNBT(registries, tag.getCompound("inventory"));
        outputHandler.deserializeNBT(registries, tag.getCompound("output"));
        progress = tag.getInt("progress");
        energyStorage.setEnergy(tag.getInt("energy"));
        AdaptiveTank.load(tag, "fluidTankCapacity", fluidTank, FLUID_CAPACITY);
        fluidTank.readFromNBT(registries, tag.getCompound("fluidTank"));
        isStructureValid = tag.getBoolean("isStructureValid");
        if (isStructureValid) structureValid = 1;
    }
}
