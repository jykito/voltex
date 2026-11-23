package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.ItemFluidPortBlockEntity;
import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Chemical multiblock port (with Mekanism): Mekanism chemical tanks instead of item slots and fluid tanks. Input or
 * output by the block ({@link #isOutput()}), like the regular port it extends.
 * <p>
 * Tanks: as many as the port upgrade opens ({@link PortUpgradeItem#tanks}: 1, 2, 4), each {@link PortUpgradeItem#chemical}
 * mB and each holding its own chemical. A chemical goes into the tank that already holds it, else into the first empty
 * tank, so a port never holds the same chemical in two tanks. Taking by chemical takes from the tank holding it, taking by
 * amount from the first non-empty tank. Radioactive chemicals are refused, as in Mekanism's ordinary tanks
 * ({@link ChemicalAttributeValidator#DEFAULT}): the port does not release radiation when broken.
 * <p>
 * From outside (Mekanism's capability, {@link #getChemicalAccess()}) the input only takes chemicals in and the output only
 * gives them out. With auto-exchange on, every 10 ticks the output pushes into the neighbours and the input pulls from
 * them, skipping neighbouring ports.
 * <p>
 * Part of the add-on API (needs Mekanism on the add-on's side): a core that opted in with
 * {@code LateMultiblockPattern.acceptsChemicalPorts()} finds these ports among its inputs and outputs and reads them with
 * {@link #chemicalTanks()} (drain the open tanks directly) and fills an output with {@link #getChemicals()}. The item and
 * fluid side of the base port is closed: {@link #acceptsItems()} and {@link #acceptsFluids()} are false.
 */
public class ChemicalPortBlockEntity extends ItemFluidPortBlockEntity {

    private static final int INTERVAL = 10;

    /** All tanks, open or not; a closed tank is always empty. */
    private final PortTank[] chemTanks = newTanks();
    /** Lists of open tanks by their count, so the core does not build a list every tick. */
    private final List<List<IChemicalTank>> views = views(chemTanks);
    private int exchangeTimer;

    /** The open tanks as one handler, without direction limits; the tank choice rule lives here. */
    private final IChemicalHandler chemicals = new IChemicalHandler() {
        @Override public int getChemicalTanks() { return openTanks(); }
        @Override public ChemicalStack getChemicalInTank(int t) { return open(t) ? chemTanks[t].getStack() : ChemicalStack.EMPTY; }
        @Override public void setChemicalInTank(int t, ChemicalStack stack) {
            if (open(t) && (stack.isEmpty() || chemTanks[t].isValid(stack))) chemTanks[t].setStack(stack);
        }
        @Override public long getChemicalTankCapacity(int t) { return open(t) ? chemTanks[t].getCapacity() : 0; }
        @Override public boolean isValid(int t, ChemicalStack stack) {
            return open(t) && chemTanks[t].isValid(stack) && tankFor(stack) == chemTanks[t];
        }
        @Override public ChemicalStack insertChemical(int t, ChemicalStack stack, Action action) {
            return open(t) && tankFor(stack) == chemTanks[t] ? chemTanks[t].insert(stack, action, AutomationType.INTERNAL) : stack;
        }
        @Override public ChemicalStack extractChemical(int t, long amount, Action action) {
            return open(t) ? chemTanks[t].extract(amount, action, AutomationType.INTERNAL) : ChemicalStack.EMPTY;
        }
        @Override public ChemicalStack insertChemical(ChemicalStack stack, Action action) {
            IChemicalTank tank = tankFor(stack);
            return tank == null ? stack : tank.insert(stack, action, AutomationType.INTERNAL);
        }
        @Override public ChemicalStack extractChemical(long amount, Action action) {
            for (IChemicalTank tank : chemicalTanks()) if (!tank.isEmpty()) return tank.extract(amount, action, AutomationType.INTERNAL);
            return ChemicalStack.EMPTY;
        }
        @Override public ChemicalStack extractChemical(ChemicalStack stack, Action action) {
            IChemicalTank tank = holding(stack);
            return tank == null ? ChemicalStack.EMPTY : tank.extract(stack.getAmount(), action, AutomationType.INTERNAL);
        }
    };

    /** Outside access: only in the port's direction. */
    private final IChemicalHandler chemicalAccess = new IChemicalHandler() {
        @Override public int getChemicalTanks() { return chemicals.getChemicalTanks(); }
        @Override public ChemicalStack getChemicalInTank(int t) { return chemicals.getChemicalInTank(t); }
        @Override public void setChemicalInTank(int t, ChemicalStack stack) { chemicals.setChemicalInTank(t, stack); }
        @Override public long getChemicalTankCapacity(int t) { return chemicals.getChemicalTankCapacity(t); }
        @Override public boolean isValid(int t, ChemicalStack stack) { return !isOutput() && chemicals.isValid(t, stack); }
        @Override public ChemicalStack insertChemical(int t, ChemicalStack stack, Action action) {
            return isOutput() ? stack : chemicals.insertChemical(t, stack, action);
        }
        @Override public ChemicalStack extractChemical(int t, long amount, Action action) {
            return isOutput() ? chemicals.extractChemical(t, amount, action) : ChemicalStack.EMPTY;
        }
        @Override public ChemicalStack insertChemical(ChemicalStack stack, Action action) {
            return isOutput() ? stack : chemicals.insertChemical(stack, action);
        }
        @Override public ChemicalStack extractChemical(long amount, Action action) {
            return isOutput() ? chemicals.extractChemical(amount, action) : ChemicalStack.EMPTY;
        }
        @Override public ChemicalStack extractChemical(ChemicalStack stack, Action action) {
            return isOutput() ? chemicals.extractChemical(stack, action) : ChemicalStack.EMPTY;
        }
    };

    /** Window data cells: tier, auto-exchange. The window draws the tanks from the synced block. */
    public static final int DATA_COUNT = 2;
    private final ContainerData windowData = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> tier();
                case 1 -> isAuto() ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {}
        @Override public int getCount() { return DATA_COUNT; }
    };

    public ChemicalPortBlockEntity(BlockPos pos, BlockState state) {
        this(ChemicalPortContent.CHEMICAL_PORT_BE.get(), pos, state);
    }

    /** For add-on chemical port types with their own block entity type; the direction comes from the block. */
    public ChemicalPortBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private PortTank[] newTanks() {
        PortTank[] all = new PortTank[PortUpgradeItem.MAX_TANKS];
        for (int i = 0; i < all.length; i++) all[i] = new PortTank();
        return all;
    }

    private static List<List<IChemicalTank>> views(PortTank[] all) {
        List<List<IChemicalTank>> out = new ArrayList<>();
        for (int n = 0; n <= all.length; n++) out.add(List.<IChemicalTank>of(all).subList(0, n));
        return out;
    }

    private boolean open(int t) { return t >= 0 && t < openTanks(); }

    // ── for the multiblock core (API) ──

    /** All open chemical tanks, {@link #openTanks()} of them. The core reads and drains them directly. */
    public List<IChemicalTank> chemicalTanks() { return views.get(Math.min(openTanks(), chemTanks.length)); }
    /** Chemical tank {@code index} of all {@link PortUpgradeItem#MAX_TANKS}, open or not (a closed tank is always empty). */
    public IChemicalTank getChemicalTank(int index) { return chemTanks[index]; }
    /** Volume of one chemical tank at the current upgrade, mB. */
    public long chemicalCapacity() { return PortUpgradeItem.chemical(tier()); }
    /**
     * The open tanks as one handler without direction limits, for the core: inserting follows the tank choice rule
     * (the tank holding that chemical, else the first empty one), so fill an output with this, not tank by tank.
     */
    public IChemicalHandler getChemicals() { return chemicals; }
    /** What pipes see through Mekanism's chemical capability: the input takes in, the output gives out. */
    public IChemicalHandler getChemicalAccess() { return chemicalAccess; }

    /** No items in a chemical port. */
    @Override public boolean acceptsItems()  { return false; }
    /** No fluids in a chemical port. */
    @Override public boolean acceptsFluids() { return false; }
    /** A chemical port has no mode to switch. */
    @Override public boolean toggleMode() { return false; }

    @Override
    public boolean isEmpty() {
        for (PortTank tank : chemTanks) if (!tank.isEmpty()) return false;
        return super.isEmpty();
    }

    /** The open tank a chemical goes into: the one already holding it, else the first empty one; null if none. */
    @Nullable
    private IChemicalTank tankFor(ChemicalStack stack) {
        if (stack.isEmpty()) return null;
        IChemicalTank same = holding(stack);
        if (same != null) return same;
        for (IChemicalTank tank : chemicalTanks()) if (tank.isEmpty()) return tank;
        return null;
    }

    /** The first open tank holding this chemical, or null. */
    @Nullable
    private IChemicalTank holding(ChemicalStack stack) {
        if (stack.isEmpty()) return null;
        for (IChemicalTank tank : chemicalTanks()) if (!tank.isEmpty() && tank.isTypeEqual(stack)) return tank;
        return null;
    }

    // ── upgrade ──

    @Override
    protected void tierChanged(int tier) {
        for (PortTank tank : chemTanks) tank.capacity = PortUpgradeItem.chemical(tier);
    }

    /** The upgrade comes out only if the tanks that would close are empty and the rest fit the new volume. */
    @Override
    protected boolean extraFits(int t) {
        int open = Math.max(1, Math.min(chemTanks.length, tankCount(t)));
        for (int i = 0; i < chemTanks.length; i++) {
            if (i >= open && !chemTanks[i].isEmpty()) return false;
            if (chemTanks[i].getStored() > PortUpgradeItem.chemical(t)) return false;
        }
        return true;
    }

    // ── auto-exchange: the output pushes, the input pulls ──

    @Override
    protected void extraTick(Level level) {
        if (!isAuto() || ++exchangeTimer < INTERVAL) return;
        exchangeTimer = 0;
        BlockPos pos = getBlockPos();
        for (Direction side : Direction.values()) {
            BlockPos at = pos.relative(side);
            if (!level.isLoaded(at)) continue;
            // skip neighbouring ports: otherwise the ports of one structure would cycle chemicals around
            if (level.getBlockState(at).getBlock() instanceof MultiblockPortBlock) continue;
            IChemicalHandler other = level.getCapability(ChemicalPortContent.CHEMICAL, at, side.getOpposite());
            if (other == null) continue;
            if (isOutput()) push(other); else pull(other);
        }
    }

    private void push(IChemicalHandler target) {
        for (IChemicalTank tank : chemicalTanks()) {
            if (tank.isEmpty()) continue;
            ChemicalStack offer = tank.getStack().copy();
            long moved = offer.getAmount() - target.insertChemical(offer, Action.EXECUTE).getAmount();
            if (moved > 0) tank.shrinkStack(moved, Action.EXECUTE);
        }
    }

    /** Each chemical the neighbour holds is asked for by name, so a neighbour with several fills several tanks. */
    private void pull(IChemicalHandler source) {
        for (int i = 0; i < source.getChemicalTanks(); i++) {
            ChemicalStack there = source.getChemicalInTank(i);
            if (there.isEmpty()) continue;
            long room = Long.MAX_VALUE - chemicals.insertChemical(there.copyWithAmount(Long.MAX_VALUE), Action.SIMULATE).getAmount();
            if (room <= 0) continue;
            ChemicalStack got = source.extractChemical(there.copyWithAmount(Math.min(room, there.getAmount())), Action.EXECUTE);
            if (got.isEmpty()) continue;
            ChemicalStack left = chemicals.insertChemical(got, Action.EXECUTE);
            if (!left.isEmpty()) source.insertChemical(left, Action.EXECUTE);
        }
    }

    // ── window ──

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new ChemicalPortMenu(id, inv, this, windowData);
    }

    // ── saving and tank sync to the client (the window draws the chemicals from the client copy) ──

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeChemicals(tag, registries);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);   // the upgrade, and with it the tank volume (tierChanged)
        ListTag list = tag.getList("chemTanks", Tag.TAG_COMPOUND);
        for (int i = 0; i < chemTanks.length; i++) {
            CompoundTag c = i < list.size() ? list.getCompound(i) : new CompoundTag();
            chemTanks[i].load(c.contains("stored") ? ChemicalStack.parseOptional(registries, c.getCompound("stored")) : ChemicalStack.EMPTY);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag t = super.getUpdateTag(registries);
        writeChemicals(t, registries);
        return t;
    }

    /** Every tank, open or not, in order; an empty tank is written without "stored", so sync empties it on the client too. */
    private void writeChemicals(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (PortTank tank : chemTanks) {
            CompoundTag c = new CompoundTag();
            if (!tank.isEmpty()) c.put("stored", tank.getStack().save(registries));
            list.add(c);
        }
        tag.put("chemTanks", list);
    }

    /** A Mekanism chemical tank whose volume follows the port upgrade; a change saves and syncs the port. */
    private final class PortTank extends BasicChemicalTank {
        private long capacity = PortUpgradeItem.chemical(0);

        PortTank() {
            super(PortUpgradeItem.chemical(0), (stack, type) -> true, (stack, type) -> true, stack -> true,
                    ChemicalAttributeValidator.DEFAULT, null, null);
        }

        @Override public long getCapacity() { return capacity; }

        @Override public void onContentsChanged() {
            ChemicalPortBlockEntity.this.setChanged();
            ChemicalPortBlockEntity.this.sync();
        }

        /** Loading and sync set the contents without the change callback. */
        void load(ChemicalStack stack) { stored = stack; }
    }
}
