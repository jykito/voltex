package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.ItemFluidPortBlockEntity;
import com.jykito.industrialcore.block.entity.MachineIO;
import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.ChemicalType;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.chemical.infuse.IInfusionHandler;
import mekanism.api.chemical.infuse.IInfusionTank;
import mekanism.api.chemical.infuse.InfuseType;
import mekanism.api.chemical.infuse.InfusionStack;
import mekanism.api.chemical.merged.BoxedChemicalStack;
import mekanism.api.chemical.merged.MergedChemicalTank;
import mekanism.api.chemical.pigment.IPigmentHandler;
import mekanism.api.chemical.pigment.IPigmentTank;
import mekanism.api.chemical.pigment.Pigment;
import mekanism.api.chemical.pigment.PigmentStack;
import mekanism.api.chemical.slurry.ISlurryHandler;
import mekanism.api.chemical.slurry.ISlurryTank;
import mekanism.api.chemical.slurry.Slurry;
import mekanism.api.chemical.slurry.SlurryStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Chemical multiblock port (with Mekanism): Mekanism chemical tanks instead of item slots and fluid tanks. Input or
 * output by the block ({@link #isOutput()}), like the regular port it extends.
 * <p>
 * Tanks: as many as the port upgrade opens ({@link PortUpgradeItem#tanks}: 1, 2, 4), each {@link PortUpgradeItem#chemical}
 * mB and each holding its own chemical. Mekanism on Forge 1.20.1 has four kinds of chemicals (gases, infuse types,
 * pigments, slurries); a port tank holds one chemical of any kind, like Mekanism's own chemical tanks, so each port tank
 * is a {@link MergedChemicalTank} of four typed tanks of which at most one is filled. A chemical goes into the tank that
 * already holds it, else into the first empty tank, so a port never holds the same chemical in two tanks. Taking by
 * chemical takes from the tank holding it, taking by amount from the first tank holding that kind. Radioactive chemicals
 * are refused, as in Mekanism's ordinary tanks ({@link ChemicalAttributeValidator#DEFAULT}): the port does not release
 * radiation when broken.
 * <p>
 * From outside (Mekanism's four chemical capabilities) the input only takes chemicals in and the output only gives them
 * out. With auto-exchange on, every 10 ticks the output pushes into the neighbours and the input pulls from them, skipping
 * neighbouring ports.
 * <p>
 * Part of the add-on API (needs Mekanism on the add-on's side): a core that opted in with
 * {@code LateMultiblockPattern.acceptsChemicalPorts()} finds these ports among its inputs and outputs, reads them with
 * {@link #chemicalTanks()} (drain the open tanks directly) and fills an output with {@link #insertChemical} or the typed
 * handlers ({@link #getGases()} and the rest). The item and fluid side of the base port is closed: {@link #acceptsItems()}
 * and {@link #acceptsFluids()} are false.
 */
public class ChemicalPortBlockEntity extends ItemFluidPortBlockEntity {

    private static final int INTERVAL = 10;

    /** All tanks, open or not; a closed tank is always empty. */
    private final PortSlot[] slots = newSlots();
    /** Lists of open tanks by their count, so the core does not build a list every tick. */
    private final List<List<MergedChemicalTank>> views = views(slots);
    private int exchangeTimer;

    /** The open tanks by kind, without direction limits; the tank choice rule lives here. */
    private final GasSide gases = new GasSide(false);
    private final InfusionSide infusions = new InfusionSide(false);
    private final PigmentSide pigments = new PigmentSide(false);
    private final SlurrySide slurries = new SlurrySide(false);
    /** Outside access: only in the port's direction. */
    private final GasSide gasAccess = new GasSide(true);
    private final InfusionSide infusionAccess = new InfusionSide(true);
    private final PigmentSide pigmentAccess = new PigmentSide(true);
    private final SlurrySide slurryAccess = new SlurrySide(true);

    private LazyOptional<IGasHandler> lazyGas = LazyOptional.empty();
    private LazyOptional<IInfusionHandler> lazyInfusion = LazyOptional.empty();
    private LazyOptional<IPigmentHandler> lazyPigment = LazyOptional.empty();
    private LazyOptional<ISlurryHandler> lazySlurry = LazyOptional.empty();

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
    public ChemicalPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private PortSlot[] newSlots() {
        PortSlot[] all = new PortSlot[PortUpgradeItem.MAX_TANKS];
        for (int i = 0; i < all.length; i++) all[i] = new PortSlot(i);
        return all;
    }

    private static List<List<MergedChemicalTank>> views(PortSlot[] all) {
        List<MergedChemicalTank> merged = new ArrayList<>();
        for (PortSlot slot : all) merged.add(slot.merged);
        List<List<MergedChemicalTank>> out = new ArrayList<>();
        for (int n = 0; n <= all.length; n++) out.add(List.copyOf(merged.subList(0, n)));
        return out;
    }

    private boolean open(int t) { return t >= 0 && t < openTanks(); }

    // ── for the multiblock core (API) ──

    /**
     * All open chemical tanks, {@link #openTanks()} of them, each a {@link MergedChemicalTank} (its
     * {@link MergedChemicalTank#getCurrent() current} kind and {@link MergedChemicalTank#getTankFromCurrent the tank of it}).
     * The core reads and drains them directly.
     */
    public List<MergedChemicalTank> chemicalTanks() { return views.get(Math.min(openTanks(), slots.length)); }
    /** Chemical tank {@code index} of all {@link PortUpgradeItem#MAX_TANKS}, open or not (a closed tank is always empty). */
    public MergedChemicalTank getChemicalTank(int index) { return slots[index].merged; }
    /** The chemical in tank {@code index} of all, open or not; an empty gas stack for an empty tank. */
    public ChemicalStack<?> chemicalIn(int index) { return slots[index].stack(); }
    /** Volume of one chemical tank at the current upgrade, mB. */
    public long chemicalCapacity() { return PortUpgradeItem.chemical(tier()); }

    /*
     * The open tanks as handlers of one kind each, without direction limits, for the core: inserting follows the tank
     * choice rule (the tank holding that chemical, else the first empty one), so fill an output with these (or with
     * insertChemical), not tank by tank.
     */
    public IGasHandler getGases() { return gases; }
    public IInfusionHandler getInfusions() { return infusions; }
    public IPigmentHandler getPigments() { return pigments; }
    public ISlurryHandler getSlurries() { return slurries; }

    /**
     * Puts a chemical of any kind into the open tanks by the tank choice rule, without direction limits (for the core).
     *
     * @return what did not fit
     */
    public ChemicalStack<?> insertChemical(ChemicalStack<?> stack, Action action) {
        if (stack instanceof GasStack s) return gases.insertChemical(s, action);
        if (stack instanceof InfusionStack s) return infusions.insertChemical(s, action);
        if (stack instanceof PigmentStack s) return pigments.insertChemical(s, action);
        if (stack instanceof SlurryStack s) return slurries.insertChemical(s, action);
        return stack;
    }

    /**
     * Takes up to {@code stack}'s amount of its chemical from the tank holding it, without direction limits (for the core).
     *
     * @return what was taken, empty if no tank holds it
     */
    public ChemicalStack<?> extractChemical(ChemicalStack<?> stack, Action action) {
        if (stack instanceof GasStack s) return gases.extractChemical(s, action);
        if (stack instanceof InfusionStack s) return infusions.extractChemical(s, action);
        if (stack instanceof PigmentStack s) return pigments.extractChemical(s, action);
        if (stack instanceof SlurryStack s) return slurries.extractChemical(s, action);
        return GasStack.EMPTY;
    }

    /** No items in a chemical port. */
    @Override public boolean acceptsItems()  { return false; }
    /** No fluids in a chemical port. */
    @Override public boolean acceptsFluids() { return false; }
    /** A chemical port has no mode to switch. */
    @Override public boolean toggleMode() { return false; }

    @Override
    public boolean isEmpty() {
        for (PortSlot slot : slots) if (!slot.isEmpty()) return false;
        return super.isEmpty();
    }

    // ── upgrade ──

    /** The upgrade comes out only if the tanks that would close are empty and the rest fit the new volume. */
    @Override
    protected boolean extraFits(int t) {
        int open = Math.max(1, Math.min(slots.length, tankCount(t)));
        for (int i = 0; i < slots.length; i++) {
            if (i >= open && !slots[i].isEmpty()) return false;
            if (slots[i].stored() > PortUpgradeItem.chemical(t)) return false;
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
            MachineIO.neighbor(level, pos, side, ChemicalPortContent.GAS).ifPresent(other -> exchange(gases, other));
            MachineIO.neighbor(level, pos, side, ChemicalPortContent.INFUSION).ifPresent(other -> exchange(infusions, other));
            MachineIO.neighbor(level, pos, side, ChemicalPortContent.PIGMENT).ifPresent(other -> exchange(pigments, other));
            MachineIO.neighbor(level, pos, side, ChemicalPortContent.SLURRY).ifPresent(other -> exchange(slurries, other));
        }
    }

    private <C extends Chemical<C>, S extends ChemicalStack<C>> void exchange(Side<C, S> mine, IChemicalHandler<C, S> other) {
        if (isOutput()) push(mine, other); else pull(mine, other);
    }

    private <C extends Chemical<C>, S extends ChemicalStack<C>> void push(Side<C, S> mine, IChemicalHandler<C, S> target) {
        for (int t = 0; t < openTanks(); t++) {
            PortTank<C, S> tank = mine.tank(t);
            if (tank.isEmpty()) continue;
            S offer = tank.createStack(tank.getStack(), tank.getStored());
            long moved = offer.getAmount() - target.insertChemical(offer, Action.EXECUTE).getAmount();
            if (moved > 0) tank.shrinkStack(moved, Action.EXECUTE);
        }
    }

    /** Each chemical the neighbour holds is asked for by name, so a neighbour with several fills several tanks. */
    private <C extends Chemical<C>, S extends ChemicalStack<C>> void pull(Side<C, S> mine, IChemicalHandler<C, S> source) {
        for (int i = 0; i < source.getTanks(); i++) {
            S there = source.getChemicalInTank(i);
            if (there.isEmpty()) continue;
            long room = Long.MAX_VALUE - mine.insertChemical(mine.copyOf(there, Long.MAX_VALUE), Action.SIMULATE).getAmount();
            if (room <= 0) continue;
            S got = source.extractChemical(mine.copyOf(there, Math.min(room, there.getAmount())), Action.EXECUTE);
            if (got.isEmpty()) continue;
            S left = mine.insertChemical(got, Action.EXECUTE);
            if (!left.isEmpty()) source.insertChemical(left, Action.EXECUTE);
        }
    }

    // ── capabilities: Mekanism's four chemical handlers, in the port's direction ──

    @Override public void onLoad() { super.onLoad(); refreshChemicalCaps(); }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        invalidateChemicalCaps();
    }

    private void refreshChemicalCaps() {
        invalidateChemicalCaps();
        lazyGas = LazyOptional.of(() -> gasAccess);
        lazyInfusion = LazyOptional.of(() -> infusionAccess);
        lazyPigment = LazyOptional.of(() -> pigmentAccess);
        lazySlurry = LazyOptional.of(() -> slurryAccess);
    }

    private void invalidateChemicalCaps() {
        lazyGas.invalidate();
        lazyInfusion.invalidate();
        lazyPigment.invalidate();
        lazySlurry.invalidate();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ChemicalPortContent.GAS) return lazyGas.cast();
        if (cap == ChemicalPortContent.INFUSION) return lazyInfusion.cast();
        if (cap == ChemicalPortContent.PIGMENT) return lazyPigment.cast();
        if (cap == ChemicalPortContent.SLURRY) return lazySlurry.cast();
        return super.getCapability(cap, side);
    }

    // ── window ──

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new ChemicalPortMenu(id, inv, this, windowData);
    }

    // ── saving and tank sync to the client (the window draws the chemicals from the client copy) ──

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeChemicals(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);   // the upgrade, and with it the tank volume
        ListTag list = tag.getList("chemTanks", Tag.TAG_COMPOUND);
        for (int i = 0; i < slots.length; i++) {
            CompoundTag c = i < list.size() ? list.getCompound(i) : new CompoundTag();
            slots[i].load(c.contains("stored") ? BoxedChemicalStack.read(c.getCompound("stored")).getChemicalStack() : GasStack.EMPTY);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = super.getUpdateTag();
        writeChemicals(t);
        return t;
    }

    /**
     * Every tank, open or not, in order; the chemical with its kind (Mekanism's boxed stack). An empty tank is written
     * without "stored", so sync empties it on the client too.
     */
    private void writeChemicals(CompoundTag tag) {
        ListTag list = new ListTag();
        for (PortSlot slot : slots) {
            CompoundTag c = new CompoundTag();
            if (!slot.isEmpty()) c.put("stored", BoxedChemicalStack.box(slot.stack()).write(new CompoundTag()));
            list.add(c);
        }
        tag.put("chemTanks", list);
    }

    // ── the tanks ──

    /** One port tank: a typed tank for each kind of chemical (in {@link ChemicalType} order), at most one of them filled. */
    private final class PortSlot {
        final PortTank<?, ?>[] byType;
        final MergedChemicalTank merged;

        PortSlot(int index) {
            GasTank gas = new GasTank(index);
            InfusionTank infusion = new InfusionTank(index);
            PigmentTank pigment = new PigmentTank(index);
            SlurryTank slurry = new SlurryTank(index);
            byType = new PortTank<?, ?>[]{gas, infusion, pigment, slurry};
            merged = MergedChemicalTank.create(gas, infusion, pigment, slurry);
        }

        boolean isEmpty() {
            for (PortTank<?, ?> tank : byType) if (!tank.isEmpty()) return false;
            return true;
        }

        /** Whether only {@code tank} of this slot may hold anything: every other kind is empty. */
        boolean freeFor(PortTank<?, ?> tank) {
            for (PortTank<?, ?> other : byType) if (other != tank && !other.isEmpty()) return false;
            return true;
        }

        ChemicalStack<?> stack() {
            for (PortTank<?, ?> tank : byType) if (!tank.isEmpty()) return tank.getStack();
            return GasStack.EMPTY;
        }

        long stored() {
            for (PortTank<?, ?> tank : byType) if (!tank.isEmpty()) return tank.getStored();
            return 0;
        }

        /** Loading and sync set the contents without the change callback. */
        void load(ChemicalStack<?> stack) {
            for (PortTank<?, ?> tank : byType) tank.clear();
            if (!stack.isEmpty()) byType[ChemicalType.getTypeFor(stack).ordinal()].loadRaw(stack);
        }
    }

    /**
     * A Mekanism chemical tank of one kind whose volume follows the port upgrade and which takes a chemical only while the
     * other kinds of its port tank are empty; a change saves and syncs the port.
     */
    private abstract class PortTank<C extends Chemical<C>, S extends ChemicalStack<C>> extends BasicChemicalTank<C, S> {
        private final int slot;

        PortTank(int slot) {
            super(PortUpgradeItem.chemical(0), (chemical, how) -> true, (chemical, how) -> true, chemical -> true,
                    ChemicalAttributeValidator.DEFAULT, null);
            this.slot = slot;
        }

        @Override public long getCapacity() { return chemicalCapacity(); }

        /** One chemical per port tank: this kind only while the other kinds of the same port tank are empty. */
        @Override public boolean isValid(S stack) { return super.isValid(stack) && slots[slot].freeFor(this); }

        @Override public void onContentsChanged() {
            ChemicalPortBlockEntity.this.setChanged();
            ChemicalPortBlockEntity.this.sync();
        }

        void clear() { stored = getEmptyStack(); }

        /** {@code stack} is of this tank's kind ({@link PortSlot#load} picks the tank by it). */
        @SuppressWarnings("unchecked")
        void loadRaw(ChemicalStack<?> stack) { stored = (S) stack; }
    }

    private final class GasTank extends PortTank<Gas, GasStack> implements IGasTank { GasTank(int slot) { super(slot); } }
    private final class InfusionTank extends PortTank<InfuseType, InfusionStack> implements IInfusionTank { InfusionTank(int slot) { super(slot); } }
    private final class PigmentTank extends PortTank<Pigment, PigmentStack> implements IPigmentTank { PigmentTank(int slot) { super(slot); } }
    private final class SlurryTank extends PortTank<Slurry, SlurryStack> implements ISlurryTank { SlurryTank(int slot) { super(slot); } }

    // ── the handlers of one kind over the open tanks ──

    /**
     * The open tanks seen as a handler of one kind of chemical. Inside (for the core) without direction limits; outside
     * (Mekanism's capability) the input only takes in and the output only gives out.
     */
    private abstract class Side<C extends Chemical<C>, S extends ChemicalStack<C>> implements IChemicalHandler<C, S> {
        private final int kind;
        private final boolean outside;

        Side(ChemicalType kind, boolean outside) {
            this.kind = kind.ordinal();
            this.outside = outside;
        }

        @SuppressWarnings("unchecked")
        PortTank<C, S> tank(int t) { return (PortTank<C, S>) slots[t].byType[kind]; }

        S copyOf(S stack, long amount) { return tank(0).createStack(stack, amount); }

        private boolean takesIn()  { return !outside || !isOutput(); }
        private boolean givesOut() { return !outside || isOutput(); }

        /** The first open tank holding this chemical, or -1. */
        private int holding(S stack) {
            if (stack.isEmpty()) return -1;
            for (int t = 0; t < openTanks(); t++) if (!tank(t).isEmpty() && tank(t).isTypeEqual(stack)) return t;
            return -1;
        }

        /** The open tank a chemical goes into: the one already holding it, else the first empty one; -1 if none. */
        private int tankFor(S stack) {
            if (stack.isEmpty()) return -1;
            int same = holding(stack);
            if (same >= 0) return same;
            for (int t = 0; t < openTanks(); t++) if (slots[t].isEmpty()) return t;
            return -1;
        }

        @Override public int getTanks() { return openTanks(); }
        @Override public S getChemicalInTank(int t) { return open(t) ? tank(t).getStack() : getEmptyStack(); }
        @Override public void setChemicalInTank(int t, S stack) {
            if (open(t) && (stack.isEmpty() || tank(t).isValid(stack))) tank(t).setStack(stack);
        }
        @Override public long getTankCapacity(int t) { return open(t) ? tank(t).getCapacity() : 0; }
        @Override public boolean isValid(int t, S stack) {
            return takesIn() && open(t) && tank(t).isValid(stack) && tankFor(stack) == t;
        }
        @Override public S insertChemical(int t, S stack, Action action) {
            return takesIn() && open(t) && tankFor(stack) == t ? tank(t).insert(stack, action, AutomationType.INTERNAL) : stack;
        }
        @Override public S extractChemical(int t, long amount, Action action) {
            return givesOut() && open(t) ? tank(t).extract(amount, action, AutomationType.INTERNAL) : getEmptyStack();
        }
        @Override public S insertChemical(S stack, Action action) {
            if (!takesIn()) return stack;
            int t = tankFor(stack);
            return t < 0 ? stack : tank(t).insert(stack, action, AutomationType.INTERNAL);
        }
        @Override public S extractChemical(long amount, Action action) {
            if (!givesOut()) return getEmptyStack();
            for (int t = 0; t < openTanks(); t++) if (!tank(t).isEmpty()) return tank(t).extract(amount, action, AutomationType.INTERNAL);
            return getEmptyStack();
        }
        @Override public S extractChemical(S stack, Action action) {
            if (!givesOut()) return getEmptyStack();
            int t = holding(stack);
            return t < 0 ? getEmptyStack() : tank(t).extract(stack.getAmount(), action, AutomationType.INTERNAL);
        }
    }

    private final class GasSide extends Side<Gas, GasStack> implements IGasHandler {
        GasSide(boolean outside) { super(ChemicalType.GAS, outside); }
    }
    private final class InfusionSide extends Side<InfuseType, InfusionStack> implements IInfusionHandler {
        InfusionSide(boolean outside) { super(ChemicalType.INFUSION, outside); }
    }
    private final class PigmentSide extends Side<Pigment, PigmentStack> implements IPigmentHandler {
        PigmentSide(boolean outside) { super(ChemicalType.PIGMENT, outside); }
    }
    private final class SlurrySide extends Side<Slurry, SlurryStack> implements ISlurryHandler {
        SlurrySide(boolean outside) { super(ChemicalType.SLURRY, outside); }
    }
}
