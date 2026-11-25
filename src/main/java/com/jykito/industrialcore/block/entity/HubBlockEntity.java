package com.jykito.industrialcore.block.entity;
import net.minecraft.core.HolderLookup;
import com.jykito.industrialcore.capability.Caps;

import com.jykito.industrialcore.block.custom.logistics.HubFaceMode;
import com.jykito.industrialcore.item.upgrade.HubUpgradeItem;
import com.jykito.industrialcore.menu.HubMenu;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.*;

public class HubBlockEntity extends BlockEntity implements MenuProvider {

    public final boolean fluid;

    /** Mode of each face, index = Direction.get3DDataValue() (0..5). */
    public final HubFaceMode[] faceModes = new HubFaceMode[6];

    /** Links into the logistics network (like the connectors). */
    public final Set<BlockPos> linkedPositions = new HashSet<>();

    /** One upgrade slot for the whole hub: the upgrade in it speeds up every face. */
    public final ItemStackHandler upgradeHandler = new ItemStackHandler(1) {
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof HubUpgradeItem;
        }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    /**
     * Upgrades from saves with one slot per face that did not go into the shared slot. They are dropped next to the hub
     * on the first server tick (the level is not there yet in load) and saved until then, so an unload loses nothing.
     */
    private final List<ItemStack> pendingDrops = new ArrayList<>();
    private static final String TAG_UPGRADES = "upgrades", TAG_PENDING = "upgradesPending";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int FILTER_SLOTS = 9; // per face (3x3)
    /** Ghost INPUT filter (what the hub puts in): index = face*9 + slot. */
    public final ItemStackHandler filterHandler = new ItemStackHandler(6 * FILTER_SLOTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public int getSlotLimit(int slot) { return 1; }
    };
    /** Ghost OUTPUT filter (what the hub pulls): index as in filterHandler. */
    public final ItemStackHandler filterOutHandler = new ItemStackHandler(6 * FILTER_SLOTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public int getSlotLimit(int slot) { return 1; }
    };
    /** Limit per INPUT filter slot (0 = no limit). Index as in filterHandler. */
    public final int[] filterCaps = new int[6 * FILTER_SLOTS];

    /** Filter handler by direction: true = output, false = input. */
    public ItemStackHandler filter(boolean output) { return output ? filterOutHandler : filterHandler; }

    /** Phantom FLUID filters (fluid hub): index = face*9 + slot. */
    public final FluidStack[] fluidFilterIn  = new FluidStack[6 * FILTER_SLOTS];
    public final FluidStack[] fluidFilterOut = new FluidStack[6 * FILTER_SLOTS];
    public FluidStack[] fluidFilter(boolean output) { return output ? fluidFilterOut : fluidFilterIn; }

    // per-face toggles
    public final boolean[] whitelist  = new boolean[6]; // default true
    public final boolean[] matchNbt   = new boolean[6];
    public final boolean[] roundRobin = new boolean[6];
    private final int[] rrIndex = new int[6];

    private final int[] tickCounter = new int[6];
    private static final int INTERVAL = 20;
    private static final int MAX_TRANSFER = 8;   // items per transfer
    private static final int MAX_MB = 500;       // mB per transfer

    public HubBlockEntity(BlockPos pos, BlockState state, boolean fluid) {
        super(ModBlockEntities.ITEM_HUB_BE.get(), pos, state);
        this.fluid = fluid;
        Arrays.fill(faceModes, HubFaceMode.OFF);
        Arrays.fill(whitelist, true);
        Arrays.fill(fluidFilterIn, FluidStack.EMPTY);
        Arrays.fill(fluidFilterOut, FluidStack.EMPTY);
    }

    public void setFluidFilter(int face, int slot, boolean output, FluidStack fluid) {
        if (face < 0 || face >= 6 || slot < 0 || slot >= FILTER_SLOTS) return;
        fluidFilter(output)[face * FILTER_SLOTS + slot] = fluid;
        setChanged(); sync();
    }

    public void toggle(int face, int which) {
        if (face < 0 || face >= 6) return;
        switch (which) {
            case 0 -> whitelist[face]  = !whitelist[face];
            case 1 -> matchNbt[face]   = !matchNbt[face];
            case 2 -> roundRobin[face] = !roundRobin[face];
        }
        setChanged(); sync();
    }

    public HubFaceMode getMode(Direction d) { return faceModes[d.get3DDataValue()]; }

    public void setMode(Direction d, HubFaceMode m) {
        faceModes[d.get3DDataValue()] = m;
        setChanged(); sync();
    }

    public void cycleMode(Direction d) { setMode(d, getMode(d).next()); }

    /** Shift-click: which 0 = toggle INPUT, 1 = toggle OUTPUT (gives OFF/INPUT/OUTPUT/BOTH). */
    public void toggleDir(int face, int which) {
        if (face < 0 || face >= 6) return;
        faceModes[face] = (which == 0) ? faceModes[face].toggleInput() : faceModes[face].toggleOutput();
        setChanged(); sync();
    }

    public void addLink(BlockPos other)    { linkedPositions.add(other);    setChanged(); sync(); }
    public void removeLink(BlockPos other) { linkedPositions.remove(other); setChanged(); sync(); }

    public void clearAllLinks(Level level) {
        for (BlockPos linked : new HashSet<>(linkedPositions)) {
            BlockEntity be = level.getBlockEntity(linked);
            if (be instanceof LogisticsNodeBlockEntity n)  n.removeLink(worldPosition);
            else if (be instanceof HubBlockEntity h)       h.removeLink(worldPosition);
        }
        linkedPositions.clear();
        setChanged(); sync();
    }

    public void sync() {
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---- upgrade ----

    /** The upgrade in the shared slot, null without one. */
    @Nullable
    private HubUpgradeItem upgrade() {
        return upgradeHandler.getStackInSlot(0).getItem() instanceof HubUpgradeItem u ? u : null;
    }

    /** Leftover upgrades from an old save go next to the hub: into the first free neighbour, else onto the hub itself. */
    private void dropPending(Level level, BlockPos pos) {
        BlockPos at = pos;
        for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN})
            if (level.getBlockState(pos.relative(d)).isAir()) { at = pos.relative(d); break; }
        for (ItemStack s : pendingDrops) Containers.dropItemStack(level, at.getX(), at.getY(), at.getZ(), s);
        pendingDrops.clear();
        setChanged();
    }

    /** Breaking the hub: the shared upgrade and any not yet dropped leftovers from an old save. */
    public void dropUpgrades(Level level, BlockPos pos) {
        ItemStack up = upgradeHandler.getStackInSlot(0);
        if (!up.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), up.copy());
        upgradeHandler.setStackInSlot(0, ItemStack.EMPTY);
        for (ItemStack s : pendingDrops) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), s);
        pendingDrops.clear();
    }

    private static boolean stronger(HubUpgradeItem a, HubUpgradeItem b) {
        if (a.getInterval() != b.getInterval()) return a.getInterval() < b.getInterval();
        return a.getMaxItems() > b.getMaxItems();
    }

    private void readUpgrades(CompoundTag tag, HolderLookup.Provider registries) {
        pendingDrops.clear();
        ListTag pending = tag.getList(TAG_PENDING, Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            ItemStack s = ItemStack.parseOptional(registries, pending.getCompound(i));
            if (!s.isEmpty()) pendingDrops.add(s);
        }
        if (!tag.contains(TAG_UPGRADES)) return;
        CompoundTag up = tag.getCompound(TAG_UPGRADES);
        // deserializeNBT resizes the handler to the saved "Size": only the one-slot layout goes in directly
        if (up.getInt("Size") == 1) upgradeHandler.deserializeNBT(registries, up);
        else migrateFaceUpgrades(up, registries);
    }

    /**
     * Old saves kept one upgrade per face (a handler of 6). The strongest one (shortest interval) takes the shared slot,
     * the rest waits in pendingDrops for the first server tick.
     */
    private void migrateFaceUpgrades(CompoundTag up, HolderLookup.Provider registries) {
        ItemStackHandler old = new ItemStackHandler(6);
        old.deserializeNBT(registries, up); // takes the saved size, whatever it is
        int best = -1;
        for (int i = 0; i < old.getSlots(); i++)
            if (old.getStackInSlot(i).getItem() instanceof HubUpgradeItem u
                    && (best < 0 || stronger(u, (HubUpgradeItem) old.getStackInSlot(best).getItem()))) best = i;
        ItemStack keep = ItemStack.EMPTY;
        for (int i = 0; i < old.getSlots(); i++) {
            ItemStack s = old.getStackInSlot(i).copy();
            if (s.isEmpty()) continue;
            if (i == best) keep = s.split(1);
            if (!s.isEmpty()) pendingDrops.add(s);
        }
        upgradeHandler.setStackInSlot(0, keep);
        if (!pendingDrops.isEmpty())
            LOGGER.info("Hub at {}: kept one upgrade for the whole hub, {} more from the old per-face slots will drop next to it",
                    worldPosition.toShortString(), pendingDrops.size());
    }

    private void writeUpgrades(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put(TAG_UPGRADES, upgradeHandler.serializeNBT(registries));
        if (pendingDrops.isEmpty()) return;
        ListTag pending = new ListTag();
        for (ItemStack s : pendingDrops) pending.add(s.save(registries));
        tag.put(TAG_PENDING, pending);
    }

    // ---- transfer (stage 1: items only, no filter/limit) ----

    public static void serverTick(Level level, BlockPos pos, BlockState state, HubBlockEntity be) {
        if (!be.pendingDrops.isEmpty()) be.dropPending(level, pos);
        if (be.fluid) { fluidTick(level, pos, be); return; }
        // the shared upgrade sets the pace of every face; each face still counts its own ticks
        HubUpgradeItem u = be.upgrade();
        int interval = u != null ? u.getInterval() : INTERVAL;
        int maxTransfer = u != null ? u.getMaxItems() : MAX_TRANSFER;
        for (Direction dir : Direction.values()) {
            int fi = dir.get3DDataValue();
            if (!be.faceModes[fi].hasOutput()) continue;

            if (++be.tickCounter[fi] < interval) continue;
            be.tickCounter[fi] = 0;

            IItemHandler source = itemHandlerAt(level, pos.relative(dir), dir.getOpposite());
            if (source == null) continue;

            List<ItemSink> sinks = be.collectItemSinks(level, fi); // fi is excluded as a receiver (anti-loop)
            if (sinks.isEmpty()) continue;
            if (be.roundRobin[fi] && sinks.size() > 1)
                java.util.Collections.rotate(sinks, -(be.rrIndex[fi] % sinks.size()));

            for (int si = 0; si < source.getSlots(); si++) {
                ItemStack peek = source.getStackInSlot(si);
                if (peek.isEmpty() || !be.matchesOutput(fi, peek)) continue; // filter of the OUTPUT face
                ItemStack sim = source.extractItem(si, maxTransfer, true);
                if (sim.isEmpty()) continue;
                int canInsert = distribute(sinks, sim, true);
                if (canInsert <= 0) continue;
                ItemStack real = source.extractItem(si, Math.min(canInsert, maxTransfer), false);
                if (real.isEmpty()) continue;
                distribute(sinks, real, false);
                be.rrIndex[fi]++;
                return;
            }
        }
    }

    private interface ItemSink { int insert(ItemStack stack, boolean sim); }

    /** Receivers: own INPUT faces (local) + PULL connectors + INPUT faces of hubs across the network. */
    private List<ItemSink> collectItemSinks(Level level, int excludeFace) {
        List<ItemSink> result = new ArrayList<>();

        for (Direction d : Direction.values()) {
            final int f = d.get3DDataValue();
            if (f == excludeFace) continue; // do not feed back into the source face (dual face)
            if (getMode(d).hasInput())
                result.add((s, sim) -> insertInputFace(level, f, s, sim));
        }

        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>(linkedPositions);
        visited.addAll(linkedPositions);
        visited.add(worldPosition);

        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            if (!level.isLoaded(cur)) continue;
            BlockEntity be = level.getBlockEntity(cur);
            if (be instanceof HubBlockEntity h && !h.fluid) {
                for (Direction d : Direction.values())
                    if (h.getMode(d).hasInput()) {
                        final int f = d.get3DDataValue();
                        result.add((s, sim) -> h.insertInputFace(level, f, s, sim));
                    }
            } else if (be instanceof LogisticsNodeBlockEntity node) {
                for (BlockPos lp : node.linkedPositions) if (visited.add(lp)) queue.add(lp);
            }
        }
        return result;
    }

    private static int distribute(List<ItemSink> sinks, ItemStack stack, boolean sim) {
        ItemStack rem = stack.copy(); int total = 0;
        for (ItemSink s : sinks) {
            if (rem.isEmpty()) break;
            int ins = s.insert(rem, sim);
            if (ins > 0) { total += ins; rem.shrink(ins); }
        }
        return total;
    }

    /** INPUT: put into the connected inventory respecting filter/limit/reserve. Returns what was inserted. */
    private int insertInputFace(Level level, int face, ItemStack stack, boolean sim) {
        if (!matchesInput(face, stack)) return 0;
        Direction d = Direction.from3DDataValue(face);
        IItemHandler dest = itemHandlerAt(level, worldPosition.relative(d), d.getOpposite());
        if (dest == null) return 0;

        int cap = capForItem(face, stack.getItem()); // -1 = no limit
        int amount = stack.getCount();
        if (cap >= 0) {
            int cur = countInHandler(dest, stack);
            amount = Math.min(amount, Math.max(0, cap - cur));
            if (amount <= 0) return 0;
            return insertManaged(dest, stack, amount, 0, sim);
        }
        return insertManaged(dest, stack, amount, reservedEmptySlots(face, dest), sim);
    }

    /** Insert up to amount: first into slots with the same item, then into empty ones, leaving reservedEmpty empty. */
    private static int insertManaged(IItemHandler dest, ItemStack stack, int amount, int reservedEmpty, boolean sim) {
        int inserted = 0;
        for (int i = 0; i < dest.getSlots() && inserted < amount; i++) {
            ItemStack in = dest.getStackInSlot(i);
            if (in.isEmpty() || !ItemStack.isSameItemSameComponents(in, stack)) continue;
            ItemStack portion = stack.copy();
            portion.setCount(Math.min(amount - inserted, stack.getMaxStackSize()));
            ItemStack rem = dest.insertItem(i, portion, sim);
            inserted += portion.getCount() - rem.getCount();
        }
        int empties = 0;
        for (int i = 0; i < dest.getSlots(); i++) if (dest.getStackInSlot(i).isEmpty()) empties++;
        int usable = Math.max(0, empties - reservedEmpty);
        for (int i = 0; i < dest.getSlots() && inserted < amount && usable > 0; i++) {
            if (!dest.getStackInSlot(i).isEmpty()) continue;
            ItemStack portion = stack.copy();
            portion.setCount(Math.min(amount - inserted, stack.getMaxStackSize()));
            ItemStack rem = dest.insertItem(i, portion, sim);
            int put = portion.getCount() - rem.getCount();
            if (put > 0) { inserted += put; usable--; }
        }
        return inserted;
    }

    private static int countInHandler(IItemHandler h, ItemStack stack) {
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, stack)) n += s.getCount();
        }
        return n;
    }

    /** Reserve of empty slots: one for each limited filter item that is not in dest right now. */
    private int reservedEmptySlots(int face, IItemHandler dest) {
        int reserved = 0;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            int idx = face * FILTER_SLOTS + i;
            ItemStack f = filterHandler.getStackInSlot(idx);
            if (f.isEmpty() || filterCaps[idx] <= 0) continue;
            if (countInHandler(dest, f) == 0) reserved++;
        }
        return reserved;
    }

    /** Limit for an item on a face: >=0 a number, -1 no limit. */
    private int capForItem(int face, net.minecraft.world.item.Item item) {
        for (int i = 0; i < FILTER_SLOTS; i++) {
            int idx = face * FILTER_SLOTS + i;
            ItemStack f = filterHandler.getStackInSlot(idx);
            if (!f.isEmpty() && f.getItem() == item) return filterCaps[idx] > 0 ? filterCaps[idx] : -1;
        }
        return -1;
    }

    /** INPUT filter of the face (what the hub puts in). */
    public boolean matchesInput(int face, ItemStack stack)  { return matches(face, stack, filterHandler); }
    /** OUTPUT filter of the face (what the hub pulls). */
    public boolean matchesOutput(int face, ItemStack stack) { return matches(face, stack, filterOutHandler); }

    /** whitelist/blacklist + optional NBT; an empty filter lets everything through. */
    private boolean matches(int face, ItemStack stack, ItemStackHandler h) {
        boolean any = false, matched = false;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            ItemStack f = h.getStackInSlot(face * FILTER_SLOTS + i);
            if (f.isEmpty()) continue;
            any = true;
            if (f.getItem() == stack.getItem() && (!matchNbt[face] || ItemStack.isSameItemSameComponents(f, stack))) { matched = true; break; }
        }
        if (!any) return true;
        return whitelist[face] ? matched : !matched;
    }

    // ---- fluid transfer (fluid hub) ----

    public boolean matchesFluidIn(int face, FluidStack f)  { return matchesFluid(face, f, fluidFilterIn); }
    public boolean matchesFluidOut(int face, FluidStack f) { return matchesFluid(face, f, fluidFilterOut); }

    private boolean matchesFluid(int face, FluidStack fluid, FluidStack[] arr) {
        boolean any = false;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            FluidStack f = arr[face * FILTER_SLOTS + i];
            if (f == null || f.isEmpty()) continue;
            any = true;
            if (f.getFluid() != fluid.getFluid()) continue;
            if (matchNbt[face] && !FluidStack.isSameFluidSameComponents(f, fluid)) continue;
            return whitelist[face];
        }
        if (!any) return true;
        return !whitelist[face];
    }

    private interface FluidSink { int fill(FluidStack fluid, boolean sim); }

    private static void fluidTick(Level level, BlockPos pos, HubBlockEntity be) {
        HubUpgradeItem u = be.upgrade();
        int interval = u != null ? u.getInterval() : INTERVAL;
        int maxMb = u != null ? u.getMaxMb() : MAX_MB;
        for (Direction dir : Direction.values()) {
            int fi = dir.get3DDataValue();
            if (!be.faceModes[fi].hasOutput()) continue;

            if (++be.tickCounter[fi] < interval) continue;
            be.tickCounter[fi] = 0;

            IFluidHandler source = fluidHandlerAt(level, pos.relative(dir), dir.getOpposite());
            if (source == null) continue;

            List<FluidSink> sinks = be.collectFluidSinks(level, fi);
            if (sinks.isEmpty()) continue;
            if (be.roundRobin[fi] && sinks.size() > 1)
                java.util.Collections.rotate(sinks, -(be.rrIndex[fi] % sinks.size()));

            for (int t = 0; t < source.getTanks(); t++) {
                FluidStack f = source.getFluidInTank(t);
                if (f.isEmpty() || !be.matchesFluidOut(fi, f)) continue; // filter of the OUTPUT face
                FluidStack sim = source.drain(new FluidStack(f.getFluid(), maxMb), IFluidHandler.FluidAction.SIMULATE);
                if (sim.isEmpty()) continue;
                int canFill = distributeFluid(sinks, sim, true);
                if (canFill <= 0) continue;
                FluidStack real = source.drain(new FluidStack(f.getFluid(), Math.min(canFill, maxMb)), IFluidHandler.FluidAction.EXECUTE);
                if (real.isEmpty()) continue;
                distributeFluid(sinks, real, false);
                be.rrIndex[fi]++;
                return;
            }
        }
    }

    /** Fluid receivers: own INPUT faces (except the source) + PULL fluid connectors + INPUT faces of fluid hubs across the network. */
    private List<FluidSink> collectFluidSinks(Level level, int excludeFace) {
        List<FluidSink> result = new ArrayList<>();

        for (Direction d : Direction.values()) {
            final int f = d.get3DDataValue();
            if (f == excludeFace) continue;
            if (getMode(d).hasInput())
                result.add((fs, sim) -> fillInputFaceFluid(level, f, fs, sim));
        }

        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>(linkedPositions);
        visited.addAll(linkedPositions);
        visited.add(worldPosition);

        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            if (!level.isLoaded(cur)) continue;
            BlockEntity be = level.getBlockEntity(cur);
            if (be instanceof HubBlockEntity h && h.fluid) {
                for (Direction d : Direction.values())
                    if (h.getMode(d).hasInput()) {
                        final int f = d.get3DDataValue();
                        result.add((fs, sim) -> h.fillInputFaceFluid(level, f, fs, sim));
                    }
            } else if (be instanceof LogisticsNodeBlockEntity node) {
                for (BlockPos lp : node.linkedPositions) if (visited.add(lp)) queue.add(lp);
            }
        }
        return result;
    }

    /** Fluid INPUT: fill the connected tank respecting the input filter. */
    private int fillInputFaceFluid(Level level, int face, FluidStack fluid, boolean sim) {
        if (!matchesFluidIn(face, fluid)) return 0;
        Direction d = Direction.from3DDataValue(face);
        IFluidHandler dest = fluidHandlerAt(level, worldPosition.relative(d), d.getOpposite());
        if (dest == null) return 0;
        return dest.fill(fluid, sim ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
    }

    private static int distributeFluid(List<FluidSink> sinks, FluidStack fluid, boolean sim) {
        FluidStack rem = fluid.copy(); int total = 0;
        for (FluidSink s : sinks) {
            if (rem.isEmpty()) break;
            int f = s.fill(rem, sim);
            if (f > 0) { total += f; rem = new FluidStack(rem.getFluid(), rem.getAmount() - f); }
        }
        return total;
    }

    @Nullable
    private static IFluidHandler fluidHandlerAt(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        var cap = Caps.get(be, Caps.FLUID_HANDLER, side);
        return cap.orElse(null);
    }

    /** Old saves (without BOTH): an OUTPUT face kept its filter in filterHandler, copy it into the output one. */
    private void migrateOutputFilter() {
        for (int face = 0; face < 6; face++) {
            if (!faceModes[face].hasOutput()) continue;
            for (int i = 0; i < FILTER_SLOTS; i++) {
                int idx = face * FILTER_SLOTS + i;
                ItemStack f = filterHandler.getStackInSlot(idx);
                if (!f.isEmpty()) filterOutHandler.setStackInSlot(idx, f.copy());
            }
        }
    }

    private static CompoundTag writeFluidFilters(FluidStack[] arr, HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < arr.length; i++)
            if (arr[i] != null && !arr[i].isEmpty()) t.put("f" + i, arr[i].save(registries));
        return t;
    }
    private static void readFluidFilters(FluidStack[] arr, CompoundTag t, HolderLookup.Provider registries) {
        Arrays.fill(arr, FluidStack.EMPTY);
        for (int i = 0; i < arr.length; i++)
            if (t.contains("f" + i)) arr[i] = FluidStack.parseOptional(registries, t.getCompound("f" + i));
    }

    private static byte[] bools6(boolean[] a) { byte[] r = new byte[6]; for (int i = 0; i < 6; i++) r[i] = (byte) (a[i] ? 1 : 0); return r; }
    private static void read6(boolean[] a, byte[] r) { if (r.length == 6) for (int i = 0; i < 6; i++) a[i] = r[i] != 0; }

    @Nullable
    private static IItemHandler itemHandlerAt(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        var cap = Caps.get(be, Caps.ITEM_HANDLER, side);
        return cap.orElse(null);
    }

    private static int insertUpTo(IItemHandler h, ItemStack stack, boolean sim) {
        ItemStack rem = stack.copy(); int before = rem.getCount();
        for (int i = 0; i < h.getSlots(); i++) { rem = h.insertItem(i, rem, sim); if (rem.isEmpty()) break; }
        return before - rem.getCount();
    }

    // ---- menu / saving ----

    @Override public Component getDisplayName() {
        return Component.translatable(fluid ? "block.industrial_core.fluid_hub" : "block.industrial_core.item_hub");
    }

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new HubMenu(id, inv, this);
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("links", linkedPositions.stream().mapToLong(BlockPos::asLong).toArray());
        byte[] modes = new byte[6];
        for (int i = 0; i < 6; i++) modes[i] = (byte) faceModes[i].ordinal();
        tag.putByteArray("modes", modes);
        writeUpgrades(tag, registries);
        tag.put("filter", filterHandler.serializeNBT(registries));
        tag.put("filterOut", filterOutHandler.serializeNBT(registries));
        tag.put("ffIn", writeFluidFilters(fluidFilterIn, registries));
        tag.put("ffOut", writeFluidFilters(fluidFilterOut, registries));
        tag.putIntArray("caps", filterCaps.clone());
        tag.putByteArray("wl", bools6(whitelist));
        tag.putByteArray("nbt", bools6(matchNbt));
        tag.putByteArray("rr", bools6(roundRobin));
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        linkedPositions.clear();
        for (long l : tag.getLongArray("links")) linkedPositions.add(BlockPos.of(l));
        byte[] modes = tag.getByteArray("modes");
        if (modes.length == 6)
            for (int i = 0; i < 6; i++) faceModes[i] = HubFaceMode.values()[modes[i]];
        else Arrays.fill(faceModes, HubFaceMode.OFF);
        readUpgrades(tag, registries);
        if (tag.contains("filter")) filterHandler.deserializeNBT(registries, tag.getCompound("filter"));
        if (tag.contains("filterOut")) filterOutHandler.deserializeNBT(registries, tag.getCompound("filterOut"));
        else migrateOutputFilter(); // old save: the OUTPUT face filter lived in filterHandler
        readFluidFilters(fluidFilterIn, tag.getCompound("ffIn"), registries);
        readFluidFilters(fluidFilterOut, tag.getCompound("ffOut"), registries);
        int[] caps = tag.getIntArray("caps");
        if (caps.length == filterCaps.length) System.arraycopy(caps, 0, filterCaps, 0, caps.length);
        else Arrays.fill(filterCaps, 0);
        if (tag.contains("wl")) read6(whitelist, tag.getByteArray("wl"));
        if (tag.contains("nbt")) read6(matchNbt, tag.getByteArray("nbt"));
        if (tag.contains("rr")) read6(roundRobin, tag.getByteArray("rr"));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { CompoundTag t = new CompoundTag(); saveAdditional(t, registries); return t; }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) { loadAdditional(tag, registries); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
