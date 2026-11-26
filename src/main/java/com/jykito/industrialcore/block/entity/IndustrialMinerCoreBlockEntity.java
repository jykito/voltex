package com.jykito.industrialcore.block.entity;
import net.minecraft.core.HolderLookup;

import com.jykito.industrialcore.block.custom.IndustrialMinerCoreBlock;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.fluid.ModFluids;
import com.jykito.industrialcore.menu.IndustrialMinerMenu;
import com.jykito.industrialcore.miner.DrillSites;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.item.custom.NaniteStrainItem;
import com.jykito.industrialcore.nanite.NaniteGenome;
import com.jykito.industrialcore.nanite.NaniteTrait;
import com.jykito.industrialcore.nanite.OreMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Industrial miner: mines by the composition of the linked drill sites (up to {@link #MAX_SITES} beacons).
 * <p>
 * Cycle of {@link #CYCLE} ticks, up to {@link #PARALLEL} ores per cycle; each ore costs {@link #ENERGY_PER_ORE} FE (drawn per tick,
 * as many ores as the energy covers this tick) and {@link #FLUID_PER_ORE} mB of drill fluid. Parallel is split evenly between enabled
 * sites, within a site the ore is chosen by its share of the layer. The world is not touched, veins do not deplete.
 * <p>
 * Nanite strain in the core slot: ore of a material the strain has affinity for comes out with a bonus (0.84 means 0.84 extra ore
 * on average), fluid is spent by the strain's multiplier. An unstable strain wears out: after a cycle, with chance
 * {@code (1 - stability) × }{@link #NANITE_WEAR_CHANCE} all its affinities lose a share.
 *
 * <h2>Ports</h2>
 * The shape is {@link LateMachines#INDUSTRIAL_MINER}, checked by the shared late multiblock pattern and drawn piece by
 * piece once formed, like the late machines ({@link LateMultiblockPattern#syncFrame}). Everything goes in and out
 * through the port blocks in its plinth sockets; neither the core nor the frame exposes anything. Each tick of a formed
 * miner: energy from the energy ports into the core's buffer, drill fluid from the input ports into its tank, the output
 * slots into the output ports. The nanite strain goes in by hand, in the window, and the sites are linked with the
 * Linker, as before.
 */
public class IndustrialMinerCoreBlockEntity extends BlockEntity implements MenuProvider, LateFrameBlock.FramedCore {

    public static final int CYCLE = 100;
    public static final int PARALLEL = 128;   // twice the old 64, well above the basic miner (balance 2026-11-26)
    public static final int ENERGY_PER_ORE = 50_000;
    public static final int FLUID_PER_ORE = 250;
    public static final int MAX_SITES = 4;
    public static final int OUTPUT_SLOTS = 27;
    private static final int ENERGY_PER_ORE_TICK = ENERGY_PER_ORE / CYCLE;
    private static final int CHECK_INTERVAL = 20;
    /** How often the linked beacons hear their answer again, in ticks (see {@link #tellBeacons}). */
    private static final int ANSWER_PERIOD = 20;
    public static final float NANITE_WEAR_CHANCE = 0.05f, NANITE_WEAR = 0.97f;

    /** What prevents work, for the status line in the window. */
    public enum Status { WORKING, NOT_FORMED, NO_SITES, NO_DATA, NO_ENERGY, NO_FLUID, OUTPUT_FULL }

    /** A linked site: where the beacon is and whether it is enabled. */
    public record Link(ResourceKey<Level> dim, BlockPos pos, boolean enabled) {}

    /** Site summary for the window (computed on the server, sent to the client in the update tag). */
    public record SiteView(ResourceKey<Level> dim, BlockPos pos, boolean enabled, boolean hasData, long total, int avgY,
                           List<Item> top, List<Integer> topPercent) {}

    private final MachineEnergy energy = MachineEnergy.consumer(2_000_000, 131_072);

    private final FluidTank tank = new FluidTank(64_000) {
        @Override public boolean isFluidValid(FluidStack stack) { return stack.getFluid() == ModFluids.SOURCE_DRILL_FLUID.get(); }
        @Override protected void onContentsChanged() { setChanged(); }
    };

    private final ItemStackHandler output = new ItemStackHandler(OUTPUT_SLOTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        // saves with 9 output slots: the size from NBT does not drop below OUTPUT_SLOTS, stacks stay in place
        @Override public void setSize(int size) { super.setSize(Math.max(size, OUTPUT_SLOTS)); }
    };

    /** Miner nanite strain; only through the window, automation does not see it. */
    private final ItemStackHandler nanites = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { genome = null; setChanged(); }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return stack.getItem() instanceof NaniteStrainItem && NaniteGenome.kindOf(stack) == NaniteGenome.Kind.MINER;
        }
        @Override public int getSlotLimit(int slot) { return 1; }
    };
    /** Strain genome from the slot, read on first access after the slot changes. */
    private @Nullable NaniteGenome genome;


    private final List<Link> links = new ArrayList<>();
    private boolean formed;
    private int progress, minParallel = PARALLEL, lastParallel, lastOres;
    private Status status = Status.NOT_FORMED;
    private int refreshCd;
    /** The last structure check (null until the first one after loading): whether formed, and where the ports stand. */
    @Nullable private LateMultiblockPattern.Result structure;
    private int checkTimer;
    /** What the linked beacons were last told (bit k: site k asked now), -1 to tell them on the next tick; and when again. */
    private int toldMask = -1, toldCd;

    /** Pools of enabled sites with data: accumulated weights for picking an ore. Refreshed every 2 s. */
    private record Pool(Item[] items, String[] materials, long[] cumulative, int avgY) {}
    private final List<Pool> pools = new ArrayList<>();

    /** Client: site summaries from the update tag (the window, the mast lamps). */
    private List<SiteView> clientSites = List.of();

    public IndustrialMinerCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INDUSTRIAL_MINER_CORE_BE.get(), pos, state);
    }

    public ItemStackHandler getOutput() { return output; }
    public ItemStackHandler getNanites() { return nanites; }

    private NaniteGenome genome() {
        if (genome == null) genome = NaniteGenome.read(nanites.getStackInSlot(0));
        return genome;
    }

    /** Drill fluid per ore, taking the strain into account. */
    private int fluidPerOre() {
        return Math.max(1, Math.round(FLUID_PER_ORE * genome().fluid()));
    }
    public List<SiteView> getClientSites() { return clientSites; }

    /**
     * The sites that take part in mining, as the client knows them: bit k is set when the k-th linked site is enabled
     * and its beacon has ore in the chosen layer (the sites the mining splits its parallel between). The k-th lamp on the
     * mast answers that site while the miner works, and the beacon answers with it ({@link #tellBeacons}). On the server
     * the same, from the summaries {@link #refresh} keeps.
     */
    public int activeSites() {
        int mask = 0;
        for (int i = 0; i < clientSites.size() && i < MAX_SITES; i++) {
            SiteView v = clientSites.get(i);
            if (v.enabled() && v.hasData() && v.total() > 0) mask |= 1 << i;
        }
        return mask;
    }

    /** Look at the structure on the next tick: a shell block asks when a block of the miner changed. */
    @Override
    public void requestCheck() { checkTimer = CHECK_INTERVAL; }

    // ───────── tick ─────────

    public void tick(Level level, BlockPos pos, BlockState state) {
        // the structure: on the first tick after loading (the ports must be known at once), then once a second or when
        // a shell block asks; formed, the miner is drawn piece by piece (its shell), else it shows its blocks again
        if (structure == null || ++checkTimer >= CHECK_INTERVAL) {
            checkTimer = 0;
            structure = LateMachines.INDUSTRIAL_MINER.validate(level, pos, state.getValue(IndustrialMinerCoreBlock.FACING));
            boolean nowFormed = structure.formed();
            if (nowFormed != formed) {
                formed = nowFormed;
                if (formed) refresh();
                else { status = Status.NOT_FORMED; lastParallel = 0; }
                setChanged();
            }
            state = LateMachines.INDUSTRIAL_MINER.syncFrame(level, pos, state, nowFormed);
        }
        if (!formed) {
            if (state.getValue(IndustrialMinerCoreBlock.LIT))
                level.setBlock(pos, state.setValue(IndustrialMinerCoreBlock.LIT, false), 3);
            tellBeacons(false);
            return;
        }
        pumpPorts(level);
        if (--refreshCd <= 0) { refreshCd = 40; refresh(); }

        status = pools.isEmpty() ? (links.isEmpty() ? Status.NO_SITES : Status.NO_DATA)
                : energy.getEnergyStored() < ENERGY_PER_ORE_TICK ? Status.NO_ENERGY
                : tank.getFluidAmount() < fluidPerOre() ? Status.NO_FLUID
                : outputFull() ? Status.OUTPUT_FULL : Status.WORKING;

        boolean working = status == Status.WORKING;
        if (working) {
            int p = Math.min(PARALLEL, energy.getEnergyStored() / ENERGY_PER_ORE_TICK);
            energy.consumeEnergy(p * ENERGY_PER_ORE_TICK);
            minParallel = Math.min(minParallel, p);
            lastParallel = p;
            if (++progress >= CYCLE) {
                int perOre = fluidPerOre();
                int n = Math.min(minParallel, tank.getFluidAmount() / perOre);
                int made = mine(level, n);
                if (made > 0) tank.drain(made * perOre, IFluidHandler.FluidAction.EXECUTE);
                if (made > 0) wearNanites(level);
                lastOres = made;
                progress = 0;
                minParallel = PARALLEL;
            }
            setChanged();
        } else {
            lastParallel = 0;
        }
        if (state.getValue(IndustrialMinerCoreBlock.LIT) != working)
            level.setBlock(pos, state.setValue(IndustrialMinerCoreBlock.LIT, working), 3);
        tellBeacons(working);
    }

    // ───────── the beacons' answer ─────────

    /**
     * Tells each linked drill beacon its site index k (its place in {@link #links}) and whether the miner asks it now:
     * the miner works ({@code working}, the core's LIT) and site k takes part ({@link #activeSites}, on the server the
     * summaries {@link #refresh} keeps), the very condition that runs mast lamp k. Sent when that changes or a link
     * changes, and again every {@link #ANSWER_PERIOD} ticks: that reaches beacons whose chunk loads later and keeps their
     * answer from lapsing ({@link DrillBeaconBlockEntity#ANSWER_LEASE}). A beacon in an unloaded chunk is skipped.
     */
    private void tellBeacons(boolean working) {
        int mask = working ? activeSites() : 0;
        if (mask == toldMask && --toldCd > 0) return;
        toldMask = mask;
        toldCd = ANSWER_PERIOD;
        GlobalPos self = self();
        for (int i = 0; i < links.size(); i++) {
            DrillBeaconBlockEntity beacon = beaconOf(links.get(i));
            if (beacon != null) beacon.answer(self, i, (mask & (1 << i)) != 0);
        }
    }

    private GlobalPos self() {
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    /** The block entity of a linked beacon, or null if its world or chunk is not loaded or it is gone. */
    @Nullable
    private DrillBeaconBlockEntity beaconOf(Link l) {
        if (!(level instanceof ServerLevel sl)) return null;
        ServerLevel at = sl.getServer().getLevel(l.dim());
        if (at == null || !at.isLoaded(l.pos())) return null;
        return at.getBlockEntity(l.pos()) instanceof DrillBeaconBlockEntity beacon ? beacon : null;
    }

    /** A beacon is no longer linked: it stops answering this miner. */
    private void forgetBeacon(Link l) {
        DrillBeaconBlockEntity beacon = beaconOf(l);
        if (beacon != null) beacon.forget(self());
    }

    /**
     * n ores split evenly across sites, within a site by the ore's share of the layer. Returns how many ores were mined
     * (fluid is spent for them); the nanite strain bonus comes on top and needs no fluid.
     */
    private int mine(Level level, int n) {
        int made = 0, k = pools.size();
        NaniteGenome g = genome();
        for (int i = 0; i < k; i++) {
            Pool pool = pools.get(i);
            int share = n / k + (i < n % k ? 1 : 0);
            long total = pool.cumulative()[pool.cumulative().length - 1];
            for (int j = 0; j < share; j++) {
                long r = (long) (level.random.nextDouble() * total);
                int idx = Arrays.binarySearch(pool.cumulative(), r + 1);
                if (idx < 0) idx = -idx - 1;
                idx = Math.min(idx, pool.items().length - 1);
                float bonus = g.effect(pool.materials()[idx]);
                if (g.has(NaniteTrait.RESONATOR) && level.random.nextFloat() < NaniteTrait.RESONATOR_CHANCE) bonus *= 2;   // resonance: double bonus
                int count = 1 + (int) bonus + (level.random.nextFloat() < bonus - (int) bonus ? 1 : 0);
                ItemStack ore = new ItemStack(pool.items()[idx], count);
                for (int s = 0; s < output.getSlots() && !ore.isEmpty(); s++) ore = output.insertItem(s, ore, false);
                if (!ore.isEmpty()) return made;   // output is full, stop splitting further
                made++;
            }
        }
        return made;
    }

    /** Strain wear per cycle: the lower the stability, the more often affinities lose a share. */
    private void wearNanites(Level level) {
        ItemStack stack = nanites.getStackInSlot(0);
        if (stack.isEmpty()) return;
        NaniteGenome g = genome();
        if (!g.wears() || level.random.nextFloat() >= (1f - g.stability()) * NANITE_WEAR_CHANCE) return;
        NaniteGenome worn = g.copy();
        worn.decay(NANITE_WEAR);
        ItemStack out = stack.copy();
        worn.write(out);
        nanites.setStackInSlot(0, out);
    }

    private boolean outputFull() {
        for (int i = 0; i < output.getSlots(); i++) {
            ItemStack s = output.getStackInSlot(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    // ───────── ports ─────────

    /**
     * The exchange with the ports of a formed miner, once a tick: energy into the core's buffer, drill fluid from the
     * input ports into the tank, the output slots into the output ports. Items in an input port stay there: the nanite
     * strain goes in by hand, as it always did.
     */
    private void pumpPorts(Level level) {
        if (structure == null) return;
        // energy: the core keeps its own buffer, the window shows it
        for (BlockPos p : structure.energy()) {
            int room = energy.getMaxEnergyStored() - energy.getEnergyStored();
            if (room <= 0) break;
            if (!(level.getBlockEntity(p) instanceof EnergyPortBlockEntity port)) continue;
            int take = Math.min(room, port.getEnergy().getEnergyStored());
            if (take <= 0) continue;
            port.getEnergy().consumeEnergy(take);
            port.setChanged();
            energy.addEnergy(take);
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
        for (FluidTank t : port.tanks()) {
            if (t.isEmpty() || !tank.isFluidValid(t.getFluid())) continue;
            int room = tank.fill(t.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
            if (room <= 0) return;
            tank.fill(t.drain(room, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** The output slots into an output port, each as much as fits. */
    private void pushOutput(ItemFluidPortBlockEntity port) {
        for (int slot = 0; slot < output.getSlots(); slot++) {
            ItemStack out = output.getStackInSlot(slot);
            if (out.isEmpty()) continue;
            int moved = out.getCount() - port.insertOutput(out.copy(), true).getCount();
            if (moved > 0) port.insertOutput(output.extractItem(slot, moved, false), false);
        }
    }

    /**
     * The core is being broken: the miner's shell turns back into frames, the hidden ports show again and the linked
     * beacons stop answering.
     */
    public void dismantle(Level level) {
        LateMachines.INDUSTRIAL_MINER.syncFrame(level, worldPosition, getBlockState(), false);
        for (Link l : links) forgetBeacon(l);
    }

    /**
     * What keeps the miner from forming, as a chat line, or null if it is formed: the first block out of place ("Frame
     * missing at x y z", as before), else the kind of port it still lacks. A fresh check, not the last one of the tick.
     */
    @Nullable
    public MutableComponent firstMismatch(Level level, BlockPos pos, BlockState state) {
        LateMultiblockPattern.Result r = LateMachines.INDUSTRIAL_MINER.validate(level, pos, state.getValue(IndustrialMinerCoreBlock.FACING));
        BlockPos at = r.at();
        return switch (r.problem()) {
            case NONE -> null;
            case WRONG_BLOCK -> Component.translatable("msg.industrial_core.industrial_miner.need_frame", at.getX(), at.getY(), at.getZ());
            case NO_INPUT -> Component.translatable("gui.industrial_core.late_core.no_input");
            case NO_OUTPUT -> Component.translatable("gui.industrial_core.late_core.no_output");
            case NO_ENERGY -> Component.translatable("gui.industrial_core.late_core.no_energy");
            case NO_HEAT -> Component.translatable("gui.industrial_core.late_core.no_heat");
            case CHEMICAL_PORT -> Component.translatable("gui.industrial_core.late_core.chemical_port", at.getX(), at.getY(), at.getZ());
            case DUPLICATE_UPGRADE -> Component.translatable("gui.industrial_core.late_core.duplicate_upgrade", at.getX(), at.getY(), at.getZ());
        };
    }

    // ───────── sites ─────────

    /** Pools and summaries from the site registry; if the window summary changed, send it to the client. */
    private void refresh() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
        DrillSites reg = DrillSites.get(sl.getServer());
        pools.clear();
        List<SiteView> views = new ArrayList<>(links.size());
        for (Link l : links) {
            DrillSites.Site site = reg.get(l.dim(), l.pos());
            boolean has = site != null && site.total() > 0;
            if (l.enabled() && has) {
                Item[] items = new Item[site.weights().size()];
                String[] materials = new String[items.length];
                long[] cum = new long[items.length];
                long acc = 0; int i = 0;
                for (Map.Entry<Item, Long> e : site.weights().entrySet()) {
                    items[i] = e.getKey(); materials[i] = OreMaterial.ore(e.getKey());
                    acc += e.getValue(); cum[i++] = acc;
                }
                if (acc > 0) pools.add(new Pool(items, materials, cum, site.avgY()));
            }
            views.add(view(l, site));
        }
        if (!views.equals(clientSites)) {
            clientSites = views;
            sync();
        }
    }

    private static SiteView view(Link l, @Nullable DrillSites.Site site) {
        List<Item> top = new ArrayList<>(3);
        List<Integer> pct = new ArrayList<>(3);
        if (site != null && site.total() > 0) {
            site.weights().entrySet().stream()
                    .sorted(Map.Entry.<Item, Long>comparingByValue().reversed()).limit(3)
                    .forEach(e -> { top.add(e.getKey()); pct.add((int) Math.round(100.0 * e.getValue() / site.total())); });
        }
        return new SiteView(l.dim(), l.pos(), l.enabled(), site != null, site == null ? 0 : site.total(), site == null ? 0 : site.avgY(), top, pct);
    }

    public enum LinkResult { ADDED, EXISTS, FULL }

    public LinkResult addSite(ResourceKey<Level> dim, BlockPos pos) {
        for (Link l : links) if (l.dim().equals(dim) && l.pos().equals(pos)) return LinkResult.EXISTS;
        if (links.size() >= MAX_SITES) return LinkResult.FULL;
        links.add(new Link(dim, pos, true));
        refresh();
        toldMask = -1;   // the new beacon hears its index on the next tick
        setChanged();
        return LinkResult.ADDED;
    }

    /** Window buttons: 0..3 enable/disable a site, 4..7 unlink (the beacons after it move up an index). */
    public void onButton(int id) {
        int i = id % MAX_SITES;
        if (i >= links.size()) return;
        if (id < MAX_SITES) { Link l = links.get(i); links.set(i, new Link(l.dim(), l.pos(), !l.enabled())); }
        else forgetBeacon(links.remove(i));
        refresh();
        toldMask = -1;
        setChanged();
    }

    // ───────── window ─────────

    private final ContainerData data = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> energy.getEnergyStored() & 0xFFFF;
                case 1 -> (energy.getEnergyStored() >> 16) & 0xFFFF;
                case 2 -> energy.getMaxEnergyStored() & 0xFFFF;
                case 3 -> (energy.getMaxEnergyStored() >> 16) & 0xFFFF;
                case 4 -> tank.getFluidAmount() & 0xFFFF;
                case 5 -> (tank.getFluidAmount() >> 16) & 0xFFFF;
                case 6 -> tank.getCapacity() & 0xFFFF;
                case 7 -> (tank.getCapacity() >> 16) & 0xFFFF;
                case 8 -> progress;
                case 9 -> CYCLE;
                case 10 -> lastParallel;
                case 11 -> lastOres;
                case 12 -> status.ordinal();
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {}
        @Override public int getCount() { return 13; }
    };

    @Override
    public Component getDisplayName() { return Component.translatable("block.industrial_core.industrial_miner_core"); }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new IndustrialMinerMenu(id, inv, this, data);
    }

    // ───────── sync, saving ─────────

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
    }

    private static CompoundTag writeLink(ResourceKey<Level> dim, BlockPos pos, boolean enabled) {
        CompoundTag t = new CompoundTag();
        t.putString("dim", dim.location().toString());
        t.putLong("pos", pos.asLong());
        t.putBoolean("on", enabled);
        return t;
    }

    private static ResourceKey<Level> dimOf(CompoundTag t) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dim")));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy.getEnergyStored());
        tag.put("tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.put("output", output.serializeNBT(registries));
        tag.put("nanites", nanites.serializeNBT(registries));
        tag.putInt("progress", progress);
        tag.putBoolean("formed", formed);
        ListTag l = new ListTag();
        for (Link k : links) l.add(writeLink(k.dim(), k.pos(), k.enabled()));
        tag.put("links", l);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.setEnergy(tag.getInt("energy"));
        tank.readFromNBT(registries, tag.getCompound("tank"));
        output.deserializeNBT(registries, tag.getCompound("output"));
        if (tag.contains("nanites")) nanites.deserializeNBT(registries, tag.getCompound("nanites"));
        genome = null;
        progress = tag.getInt("progress");
        formed = tag.getBoolean("formed");
        links.clear();
        for (Tag t : tag.getList("links", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            links.add(new Link(dimOf(c), BlockPos.of(c.getLong("pos")), c.getBoolean("on")));
        }
    }

    /** Only site summaries go to the client (energy and the rest go through the window). */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (SiteView v : clientSites) {
            CompoundTag t = writeLink(v.dim(), v.pos(), v.enabled());
            t.putBoolean("has", v.hasData());
            t.putLong("total", v.total());
            t.putInt("y", v.avgY());
            ListTag top = new ListTag();
            for (int i = 0; i < v.top().size(); i++) {
                CompoundTag o = new CompoundTag();
                o.putString("i", String.valueOf(BuiltInRegistries.ITEM.getKey(v.top().get(i))));
                o.putInt("p", v.topPercent().get(i));
                top.add(o);
            }
            t.put("top", top);
            list.add(t);
        }
        tag.put("views", list);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        clientSites = readViews(tag.getList("views", Tag.TAG_COMPOUND));
    }

    private static List<SiteView> readViews(ListTag list) {
        List<SiteView> out = new ArrayList<>(list.size());
        for (Tag t : list) {
            CompoundTag c = (CompoundTag) t;
            List<Item> top = new ArrayList<>();
            List<Integer> pct = new ArrayList<>();
            for (Tag o : c.getList("top", Tag.TAG_COMPOUND)) {
                CompoundTag oc = (CompoundTag) o;
                top.add(BuiltInRegistries.ITEM.get(ResourceLocation.parse(oc.getString("i"))));
                pct.add(oc.getInt("p"));
            }
            out.add(new SiteView(dimOf(c), BlockPos.of(c.getLong("pos")), c.getBoolean("on"), c.getBoolean("has"),
                    c.getLong("total"), c.getInt("y"), top, pct));
        }
        return out;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** By default the packet calls load() and would reset the client fields; only summaries arrive here. */
    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        if (pkt.getTag() != null) handleUpdateTag(pkt.getTag(), registries);
    }
}
