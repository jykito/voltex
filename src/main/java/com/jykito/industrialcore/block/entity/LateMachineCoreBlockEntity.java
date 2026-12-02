package com.jykito.industrialcore.block.entity;
import com.jykito.industrialcore.api.MultiblockEnergyPort;

import com.jykito.industrialcore.block.custom.LateMachineCoreBlock;
import com.jykito.industrialcore.block.custom.MechanismUpgradeBlock;
import com.jykito.industrialcore.menu.LateMachineCoreMenu;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.LateRecipe;
import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.item.custom.NaniteStrainItem;
import com.jykito.industrialcore.nanite.NaniteGenome;
import com.jykito.industrialcore.nanite.NaniteProcessing;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Late multiblock core. It has no slots of its own: it takes input from input ports (items and fluid
 * by port mode), puts the result (items and/or fluid) into output ports, pulls energy from connectors (GregTech model).
 * The shape and recipes come from the core block.
 * <p>
 * Batch: the first recipe the inputs are enough for, up to {@link #parallel()} operations per cycle,
 * as many as the inputs and output room allow. Time comes from the recipe, energy is the recipe usage times the number of
 * operations. Upgrades (at most one of each kind, {@link MechanismUpgradeBlock}): parallel raises the operations; speed
 * shortens the batch to a share of the recipe's time (tier III: one tick) while the batch's energy is the recipe's times a
 * surcharge, drawn over the shorter batch; no pause starts the next batch right after a finished one. Upgrades of add-on
 * kinds (API) do nothing here: an add-on core reads them with {@link #upgradeLevel} and applies them itself; the window
 * lists them ({@link #addonUpgrades}).
 * <p>
 * Energy is paid tick by tick: a tick's step of the batch is taken once its share is drawn from the energy ports. When
 * the ports hold less than a step (a very short batch can cost more than their buffer), the share is gathered over
 * several ticks, so the batch never stalls; the energy is the same.
 * <p>
 * Heat (liquefier): a recipe with a threshold runs only while the total heat in the heat ports is not below the threshold.
 * Heat is not spent, the ports cool down by themselves without inflow.
 */
public class LateMachineCoreBlockEntity extends BlockEntity implements MenuProvider, com.jykito.industrialcore.block.custom.LateFrameBlock.FramedCore {

    /** Parallel without upgrade blocks; parallel blocks add their bonus to it. */
    public static final int BASE_PARALLEL = 64;
    private static final int CHECK_INTERVAL = 20, IDLE_INTERVAL = 10;
    /** Number of ContainerData slots; the menu on the client creates the same number. */
    public static final int DATA_COUNT = 33;

    private LateMultiblockPattern.Result structure;
    private int checkTimer, idleTimer;

    // current batch; the recipe is stored by id and looked up again after the world loads
    @Nullable private ResourceLocation jobId;
    @Nullable private LateRecipe job;
    private int jobOps, progress, maxProgress;
    /** FE a step of the batch costs, and what is already drawn toward the next step. */
    private long energyPerTick, paid;

    // snapshot for the GUI
    private int energyStored, energyCap, heat;
    /** Heat the first recipe that has input and output room is still waiting for (0 = none), for the GUI. */
    private int heatWanted;

    /** Core mode index (always 0 for cores without modes). */
    private int mode;

    private final ContainerData data = new ContainerData() {
        @Override public int get(int i) {
            LateMultiblockPattern.Result r = structure;
            BlockPos at = r != null && r.at() != null ? r.at().subtract(worldPosition) : BlockPos.ZERO;
            // the product shown in the window: the item result, else the fluid result (slot 32 tells which registry the id is in)
            boolean fluidOut = job != null && job.result().isEmpty() && !job.fluidResult().isEmpty();
            int outId = job == null ? -1
                    : !job.result().isEmpty() ? BuiltInRegistries.ITEM.getId(job.result().getItem())
                    : fluidOut ? BuiltInRegistries.FLUID.getId(job.fluidResult().getFluid()) : -1;
            return switch (i) {
                case 0 -> r != null && r.formed() ? 1 : 0;
                case 1 -> r == null ? 0 : r.problem().ordinal();
                case 2 -> r == null ? 0 : r.expected().ordinal();
                case 3 -> at.getX();
                case 4 -> at.getY();
                case 5 -> at.getZ();
                case 6 -> progress;
                case 7 -> maxProgress;
                case 8 -> energyStored & 0xFFFF;
                case 9 -> (energyStored >>> 16) & 0xFFFF;
                case 10 -> energyCap & 0xFFFF;
                case 11 -> (energyCap >>> 16) & 0xFFFF;
                case 12 -> parallel();
                case 13 -> jobOps;
                case 14 -> r == null ? 0 : r.inputs().size();
                case 15 -> r == null ? 0 : r.outputs().size();
                case 16 -> r == null ? 0 : r.energy().size();
                case 17 -> shownEnergy() & 0xFFFF;
                case 18 -> (shownEnergy() >>> 16) & 0xFFFF;
                case 19 -> outId & 0xFFFF;
                case 20 -> (outId >>> 16) & 0xFFFF;
                case 21 -> 100 - timePercent();
                case 22 -> mode;
                case 23 -> ((LateMachineCoreBlock) getBlockState().getBlock()).modes().size();
                case 24 -> heat & 0xFFFF;
                case 25 -> (heat >>> 16) & 0xFFFF;
                case 26 -> job == null ? heatWanted : job.heat();
                case 27 -> ((LateMachineCoreBlock) getBlockState().getBlock()).pattern().needsHeat() ? 1 : 0;
                case 28 -> r == null ? 0 : r.heat().size();
                case 29 -> speedTier();
                case 30 -> noPause() ? 1 : 0;
                // a step of the batch costs more than the energy ports can hold: it is paid over several ticks (GUI hint)
                case 31 -> job != null && energyPerTick > energyCap ? 1 : 0;
                case 32 -> fluidOut ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {}
        @Override public int getCount() { return DATA_COUNT; }
    };

    /** Processor strain: only the multiblock ore washer has a slot for it ({@link #acceptsNanites}). */
    private final ItemStackHandler nanites = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return acceptsNanites() && stack.getItem() instanceof NaniteStrainItem && NaniteGenome.kindOf(stack) == NaniteGenome.Kind.PROCESSOR;
        }
        @Override public int getSlotLimit(int slot) { return 1; }
    };

    public ItemStackHandler getNanites() { return nanites; }
    public boolean acceptsNanites() { return getBlockState().getBlock() == ModBlocks.MULTIBLOCK_WASHER.get(); }

    public LateMachineCoreBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.LATE_MACHINE_CORE_BE.get(), pos, state);
    }

    /**
     * For other mods' machines on this logic (API): their own block entity type, registered for their core blocks
     * (which override {@code LateMachineCoreBlock.blockEntityType()} and {@code newBlockEntity}).
     */
    public LateMachineCoreBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ── concealed machines (API): what the core's renderer draws ──

    /** Formed state and the port in each socket (block id or ""), as last sent to the client. */
    private boolean renderFormed;
    private List<String> renderSockets = List.of();

    /** An upgrade of an add-on's kind in the machine and its tier, as the core window lists it. */
    public record ShownUpgrade(com.jykito.industrialcore.api.UpgradeKind kind, int tier) {}

    /** The upgrades of add-on kinds in the formed machine, as last sent to the client (Voltex's own kinds are not in it). */
    private List<ShownUpgrade> shownUpgrades = List.of();

    /**
     * Client and server: the upgrades of add-on kinds in the formed machine with their tiers, in schema order, for the
     * core window (on the client as last sent). Voltex's built-in kinds are left out: the window shows them by their effect.
     */
    public List<ShownUpgrade> addonUpgrades() { return shownUpgrades; }

    /** Server: the tier of the upgrade of this kind in the formed machine, 0 without one (API). */
    public int upgradeLevel(com.jykito.industrialcore.api.UpgradeKind kind) {
        return structure == null || !structure.formed() ? 0 : structure.level(kind);
    }

    /** Server: the tier of every upgrade kind in the formed machine, built-in and add-on kinds (API). */
    public java.util.Map<com.jykito.industrialcore.api.UpgradeKind, Integer> upgrades() {
        return structure == null || !structure.formed() ? java.util.Map.of() : structure.upgrades();
    }

    /** Sends the add-on upgrades to the client when they changed; a machine without any never sends anything here. */
    private void syncAddonUpgrades(Level level, BlockState state) {
        List<ShownUpgrade> now = new ArrayList<>();
        if (structure.formed())
            for (java.util.Map.Entry<com.jykito.industrialcore.api.UpgradeKind, Integer> e : structure.upgrades().entrySet())
                if (!com.jykito.industrialcore.api.VoltexUpgradeKinds.isBuiltIn(e.getKey())) now.add(new ShownUpgrade(e.getKey(), e.getValue()));
        if (!now.equals(shownUpgrades)) {
            shownUpgrades = List.copyOf(now);
            setChanged();
            level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    /** Client: whether the machine is formed, for a renderer that draws the whole machine. */
    public boolean isFormedForRender() { return renderFormed; }
    /** Client: the port standing in each socket in schema order, as a block id, or "" for a blank plug. */
    public List<String> socketPorts() { return renderSockets; }

    /**
     * The last check of the structure (API 3): {@code formed()} and the positions of its input, output, energy and heat
     * ports. Null before the first check after loading. With the hooks below an add-on core reads port types of its own
     * here, the chemical ports among them.
     */
    public @Nullable LateMultiblockPattern.Result structure() { return structure; }

    /** The block entities of the input ports of the formed structure, of every port type (API 3); empty when it is not formed. */
    public List<BlockEntity> inputPortEntities() { return portEntities(true); }

    /** The block entities of the output ports of the formed structure, of every port type (API 3); empty when it is not formed. */
    public List<BlockEntity> outputPortEntities() { return portEntities(false); }

    private List<BlockEntity> portEntities(boolean inputs) {
        List<BlockEntity> out = new ArrayList<>();
        if (level == null || structure == null || !structure.formed()) return out;
        for (BlockPos p : inputs ? structure.inputs() : structure.outputs()) {
            BlockEntity be = level.getBlockEntity(p);
            if (be != null) out.add(be);
        }
        return out;
    }

    // ── add-on hooks (API 3): inputs and outputs of the add-on's own; Voltex's machines leave them as they are ──

    /**
     * How many operations of {@code recipe} the add-on's own inputs allow (a chemical, data in an item, anything in its
     * ports), on top of the recipe's items and fluid. Asked when a batch is looked for (only for a recipe whose items and
     * fluid are there) and again when it ends: a batch whose inputs are gone by then is dropped, as with items.
     * Default: no limit.
     */
    protected int addonAvailable(Level level, LateRecipe recipe) { return Integer.MAX_VALUE; }

    /**
     * How many operations of {@code recipe} the add-on's own outputs have room for. Asked like {@link #addonAvailable};
     * when the room is short at the end, the batch waits, as with a full output port. Default: no limit.
     */
    protected int addonRoom(Level level, LateRecipe recipe) { return Integer.MAX_VALUE; }

    /**
     * Whether {@code recipe} makes something of the add-on's own in {@link #onBatchDone}, so it runs without an item or
     * fluid result (loot rolled from what went in, say); the core skips a recipe with neither otherwise. Default: no.
     */
    protected boolean addonResult(LateRecipe recipe) { return false; }

    /**
     * The end of a batch of {@code ops} operations, after the recipe's items and fluid are taken and its results given:
     * take the add-on's own inputs, give its own outputs, or change an item in a port (write data into a catalyst, say).
     * Server side; {@link #addonAvailable} and {@link #addonRoom} have just allowed {@code ops}. Default: nothing.
     */
    protected void onBatchDone(Level level, LateRecipe recipe, int ops) {}

    /** Operations the inputs allow: the recipe's items and fluid, then the add-on's own (asked only when the first allow any). */
    private int availableOps(Level level, Ports ports, LateRecipe r) {
        int ops = available(ports, r);
        return ops <= 0 ? ops : Math.min(ops, addonAvailable(level, r));
    }

    /** Operations the outputs have room for: the recipe's results, then the add-on's own (asked only when the first fit any). */
    private int roomOps(Level level, Ports ports, LateRecipe r) {
        int ops = outputRoom(ports, r);
        return ops <= 0 ? ops : Math.min(ops, addonRoom(level, r));
    }

    /**
     * Called when the structure forms or breaks apart (and once on the first check after loading). Add-on machines hide
     * or show their own frame here; the ports in sockets are handled by the core itself. Must be idempotent.
     */
    protected void onFormedChanged(Level level, boolean formed) {}

    /** Look at the structure on the next tick: a frame block asks when a block of the machine changed. */
    @Override
    public void requestCheck() { checkTimer = CHECK_INTERVAL; }

    /** The core is gone: show the ports again and let the add-on show its frame. */
    public void dismantle(Level level) {
        LateMachineCoreBlock block = (LateMachineCoreBlock) getBlockState().getBlock();
        // a machine drawn piece by piece: its frames turn back into casing (LateMultiblockPattern.syncFrame)
        if (block.pattern().isFramed()) block.pattern().syncFrame(level, worldPosition, getBlockState(), false);
        if (block.pattern().isConcealed())
            for (BlockPos p : block.pattern().socketPositions(worldPosition, getBlockState().getValue(LateMachineCoreBlock.FACING)))
                setConcealed(level, p, false);
        if (structure != null && structure.formed()) onFormedChanged(level, false);
    }

    private void syncConcealed(Level level, BlockState state, LateMultiblockPattern pattern) {
        boolean formed = structure.formed();
        for (BlockPos p : pattern.socketPositions(worldPosition, state.getValue(LateMachineCoreBlock.FACING))) setConcealed(level, p, formed);
        List<String> now = new ArrayList<>();
        for (LateMultiblockPattern.Socket s : structure.sockets())
            now.add(s.port() == null ? "" : BuiltInRegistries.BLOCK.getKey(s.port()).toString());
        if (formed != renderFormed || !now.equals(renderSockets)) {
            renderFormed = formed;
            renderSockets = List.copyOf(now);
            setChanged();
            level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    private static void setConcealed(Level level, BlockPos p, boolean on) {
        BlockState st = level.getBlockState(p);
        if (st.getBlock() instanceof com.jykito.industrialcore.block.custom.MultiblockPortBlock
                && st.getValue(com.jykito.industrialcore.block.custom.MultiblockPortBlock.CONCEALED) != on)
            level.setBlock(p, st.setValue(com.jykito.industrialcore.block.custom.MultiblockPortBlock.CONCEALED, on), net.minecraft.world.level.block.Block.UPDATE_ALL);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("RFormed", renderFormed);
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (String s : renderSockets) l.add(net.minecraft.nbt.StringTag.valueOf(s));
        t.put("RSockets", l);
        // the add-on upgrades only when there are any, so a machine without them sends what it always did
        if (!shownUpgrades.isEmpty()) {
            net.minecraft.nbt.ListTag u = new net.minecraft.nbt.ListTag();
            for (ShownUpgrade s : shownUpgrades) {
                CompoundTag e = new CompoundTag();
                e.putString("kind", s.kind().id().toString());
                e.putInt("tier", s.tier());
                u.add(e);
            }
            t.put("RUpgrades", u);
        }
        return t;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        renderFormed = tag.getBoolean("RFormed");
        List<String> l = new ArrayList<>();
        for (net.minecraft.nbt.Tag e : tag.getList("RSockets", net.minecraft.nbt.Tag.TAG_STRING)) l.add(e.getAsString());
        renderSockets = List.copyOf(l);
        List<ShownUpgrade> u = new ArrayList<>();
        for (net.minecraft.nbt.Tag e : tag.getList("RUpgrades", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            ResourceLocation id = ResourceLocation.tryParse(c.getString("kind"));
            com.jykito.industrialcore.api.UpgradeKind kind = id == null ? null : com.jykito.industrialcore.api.VoltexUpgradeKinds.get(id);
            if (kind != null) u.add(new ShownUpgrade(kind, c.getInt("tier")));
        }
        shownUpgrades = List.copyOf(u);
    }

    @Nullable @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt) {
        if (pkt.getTag() != null) handleUpdateTag(pkt.getTag());
    }

    /**
     * The formed late machines drawn piece by piece are drawn around their core ({@code client.LateFramedRenderer}), so
     * the render box takes the whole machine: how far it reaches from the core sideways and up or down, in blocks, the
     * same for every facing (a machine added to the renderer's {@code machineOf} gets its line here). A core not listed
     * here draws nothing there. Forge 1.20.1 asks the block entity for this box, NeoForge 1.21.1 asks the renderer.
     * An add-on machine on the renderer (API 3, {@code api.client.FramedMachines}) with a core block entity of this class
     * or a subclass takes the reach it was registered with ({@link #addonReach}).
     */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(worldPosition);
        BlockState s = getBlockState();
        if (s.is(ModBlocks.MULTIBLOCK_MACERATOR.get())) return box.inflate(3, 4, 3);
        if (s.is(ModBlocks.MULTIBLOCK_FURNACE.get())) return box.inflate(3, 5, 3);
        if (s.is(ModBlocks.MULTIBLOCK_COMPRESSOR.get())) return box.inflate(5, 5, 5);
        if (s.is(ModBlocks.MULTIBLOCK_WASHER.get())) return box.inflate(5, 3, 5);
        if (s.is(ModBlocks.MULTIBLOCK_CRAFTER.get())) return box.inflate(4, 3, 4);
        if (s.is(ModBlocks.MULTIBLOCK_FLUID_ENRICHER.get())) return box.inflate(5, 4, 5);
        if (s.is(ModBlocks.MULTIBLOCK_ROLLING_MILL.get())) return box.inflate(4, 4, 4);
        if (s.is(ModBlocks.MULTIBLOCK_LIQUEFIER.get())) return box.inflate(5, 4, 5);
        if (s.is(ModBlocks.MULTIBLOCK_BLAST_FURNACE.get())) return box.inflate(4, 5, 4);
        if (s.is(ModBlocks.MULTIBLOCK_MAGNET.get())) return box.inflate(5, 8, 5);
        int[] reach = ADDON_REACH.get(s.getBlock());
        return reach != null ? box.inflate(reach[0], reach[1], reach[0]) : box;
    }

    /** How far each add-on machine on the framed renderer reaches from its core, {sideways, up or down}, by core block. */
    private static final java.util.Map<net.minecraft.world.level.block.Block, int[]> ADDON_REACH = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The render box of an add-on machine's core (API 3, set by {@code api.client.FramedMachines.register}): how far the
     * machine reaches from {@code core} sideways and up or down, in blocks, the same for every facing.
     */
    public static void addonReach(net.minecraft.world.level.block.Block core, int reachH, int reachV) {
        ADDON_REACH.put(core, new int[]{reachH, reachV});
    }

    public int parallel() { return BASE_PARALLEL + (structure == null ? 0 : structure.parallelBonus()); }

    /** The speed block's tier, 0 without one. */
    private int speedTier() { return structure == null ? 0 : structure.speedTier(); }
    /** Whether the no-pause block stands in the machine. */
    private boolean noPause() { return structure != null && structure.noPause(); }

    /** A batch's length in percent of the recipe's time (0 = one tick). */
    private int timePercent() { return MechanismUpgradeBlock.timePercent(speedTier()); }

    /** FE/t for the GUI: a step's cost, as an int. */
    private int shownEnergy() { return (int) Math.min(Integer.MAX_VALUE, energyPerTick); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, LateMachineCoreBlockEntity be) {
        be.tick(level, pos, state);
    }

    private void tick(Level level, BlockPos pos, BlockState state) {
        LateMachineCoreBlock block = (LateMachineCoreBlock) state.getBlock();
        if (structure == null || ++checkTimer >= CHECK_INTERVAL) {
            checkTimer = 0;
            boolean first = structure == null;
            boolean wasFormed = !first && structure.formed();
            structure = block.pattern().validate(level, pos, state.getValue(LateMachineCoreBlock.FACING));
            if (!wasFormed && structure.formed())
                com.jykito.industrialcore.advancement.VoltexEventTrigger.award(level, pos, 16,
                        com.jykito.industrialcore.advancement.VoltexEventTrigger.LATE_FORMED);
            if (first || wasFormed != structure.formed()) onFormedChanged(level, structure.formed());
            // a machine drawn piece by piece: formed, its casing turns into the frame; else its frames back into casing
            if (block.pattern().isFramed()) state = block.pattern().syncFrame(level, pos, state, structure.formed());
            if (block.pattern().isConcealed()) syncConcealed(level, state, block.pattern());
            syncAddonUpgrades(level, state);
        }
        List<MultiblockEnergyPort> energy = energyPorts(level);
        energyStored = 0; energyCap = 0;
        for (MultiblockEnergyPort e : energy) {
            energyStored = (int) Math.min(Integer.MAX_VALUE, (long) energyStored + e.energyStored());
            energyCap = (int) Math.min(Integer.MAX_VALUE, (long) energyCap + e.energyCapacity());
        }
        heat = heat(level);

        if (!structure.formed()) { resetJob(); setLit(level, pos, state, false); return; }

        Ports ports = ports(level);
        if (job == null && jobId != null) job = find(block.recipes(mode).all(level), jobId);   // after the world loads
        if (job == null) {
            jobId = null; jobOps = 0;
            if (++idleTimer < IDLE_INTERVAL || !startJob(level, block, ports)) { setLit(level, pos, state, false); return; }
        }

        if (progress < maxProgress) {
            // cooled below the threshold: the cycle stands, energy is not spent
            boolean powered = false;
            if (heat >= job.heat()) {
                paid += drawEnergy(energy, energyPerTick - paid);
                if (paid >= energyPerTick) { paid -= energyPerTick; progress++; powered = true; }
            }
            setLit(level, pos, state, powered);
            setChanged();
            return;
        }
        // cycle done: deliver if the input is still there and the output fits; otherwise wait
        if (availableOps(level, ports, job) < jobOps) { resetJob(); setChanged(); return; }
        if (roomOps(level, ports, job) < jobOps) { setLit(level, pos, state, false); return; }
        consume(ports, job, jobOps);
        // the chance is rolled for each operation separately, like a single machine; room is reserved for the worst case
        if (!job.result().isEmpty()) {
            int made = rolls(level, jobOps, job.resultChance());
            insert(ports.outputs, job.result(), job.result().getCount() * made);
            if (acceptsNanites()) naniteBonus(level, ports, made);
        }
        if (!job.byproduct().isEmpty())
            insert(ports.outputs, job.byproduct(), job.byproduct().getCount() * rolls(level, jobOps, job.byproductChance()));
        if (!job.fluidResult().isEmpty()) fill(ports.fluidOutputs, job.fluidResult(), job.fluidResult().getAmount() * jobOps);
        onBatchDone(level, job, jobOps);
        resetJob();
        // no pause: the next batch is looked for on the next tick (a failed look still waits, as without the block)
        if (noPause()) idleTimer = IDLE_INTERVAL;
        setChanged();
    }

    private boolean startJob(Level level, LateMachineCoreBlock block, Ports ports) {
        idleTimer = 0;
        int wanted = 0;
        for (LateRecipe r : block.recipes(mode).all(level)) {
            if (r.result().isEmpty() && r.fluidResult().isEmpty() && !addonResult(r)) continue;
            if (r.heat() > heat) {
                if (availableOps(level, ports, r) > 0 && roomOps(level, ports, r) > 0) wanted = wanted == 0 ? r.heat() : Math.min(wanted, r.heat());
                continue;
            }
            int ops = Math.min(parallel(), Math.min(availableOps(level, ports, r), roomOps(level, ports, r)));
            if (ops <= 0) continue;
            job = r; jobId = r.id(); jobOps = ops;
            heatWanted = 0;
            progress = 0;
            // the batch's energy is the recipe's (FE/t x operations x time) times the speed surcharge, spread over its steps
            maxProgress = Math.max(1, (int) Math.ceil(r.time() * timePercent() / 100.0));
            long total = (long) r.energyPerTick() * ops * Math.max(1, r.time()) * MechanismUpgradeBlock.energyPermille(speedTier()) / 1000;
            energyPerTick = (total + maxProgress - 1) / maxProgress;
            paid = 0;
            return true;
        }
        heatWanted = wanted;
        return false;
    }

    /**
     * Processor: of the {@code made} products that dropped, part comes out a second time, as much as fits into the output ports.
     * The material comes from the recipe input; strain wear is counted over all operations of the batch.
     */
    private void naniteBonus(Level level, Ports ports, int made) {
        ItemStack strain = nanites.getStackInSlot(0);
        if (strain.isEmpty() || job.items().length == 0) return;
        ItemStack[] inputs = job.items()[0].getItems();
        if (inputs.length == 0) return;
        int extra = NaniteProcessing.extra(level, strain, inputs[0].getItem(), made);
        int per = Math.max(1, job.result().getCount());
        extra = Math.min(extra, capacity(ports.outputs, job.result()) / per);
        if (extra > 0) insert(ports.outputs, job.result(), per * extra);
        nanites.setStackInSlot(0, NaniteProcessing.wear(level, strain, jobOps));
    }

    /** Next mode, cycling. The current batch is reset: input is only consumed at the end of a cycle, so nothing is lost. */
    public boolean cycleMode() {
        int count = ((LateMachineCoreBlock) getBlockState().getBlock()).modes().size();
        if (count < 2) return false;
        mode = (mode + 1) % count;
        resetJob();
        idleTimer = IDLE_INTERVAL;     // a new recipe is looked up right away, without a pause
        setChanged();
        return true;
    }

    private void resetJob() {
        job = null; jobId = null;
        jobOps = 0; progress = 0; maxProgress = 0; energyPerTick = 0; paid = 0;
    }

    @Nullable
    private static LateRecipe find(List<LateRecipe> all, ResourceLocation id) {
        for (LateRecipe r : all) if (r.id().equals(id)) return r;
        return null;
    }

    // ── ports ──

    private record Ports(List<ItemFluidPortBlockEntity> items, List<ItemFluidPortBlockEntity> fluids,
                         List<ItemFluidPortBlockEntity> outputs, List<ItemFluidPortBlockEntity> fluidOutputs) {}

    private Ports ports(Level level) {
        List<ItemFluidPortBlockEntity> items = new ArrayList<>(), fluids = new ArrayList<>();
        List<ItemFluidPortBlockEntity> outputs = new ArrayList<>(), fluidOutputs = new ArrayList<>();
        for (BlockPos p : structure.inputs())
            if (level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port) {
                port.linkCore(worldPosition);   // the pattern port is labelled in the AE2 terminal with this machine's name
                if (port.acceptsItems()) items.add(port);
                if (port.acceptsFluids()) fluids.add(port);   // an "items + fluid" input goes into both lists
            }
        for (BlockPos p : structure.outputs())
            if (level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port) {
                port.linkCore(worldPosition);
                if (port.acceptsItems()) outputs.add(port);
                if (port.acceptsFluids()) fluidOutputs.add(port);   // an "items + fluid" output into both as well
            }
        return new Ports(items, fluids, outputs, fluidOutputs);
    }

    /** Total heat in all heat ports of the structure. */
    private int heat(Level level) {
        long sum = 0;
        if (structure != null)
            for (BlockPos p : structure.heat())
                if (level.getBlockEntity(p) instanceof HeatPortBlockEntity port) sum += port.getHeat();
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    /** The energy ports of the structure: Voltex's connector or any add-on port whose block entity is a {@link MultiblockEnergyPort}. */
    private List<MultiblockEnergyPort> energyPorts(Level level) {
        List<MultiblockEnergyPort> out = new ArrayList<>();
        if (structure == null) return out;
        for (BlockPos p : structure.energy())
            if (level.getBlockEntity(p) instanceof MultiblockEnergyPort port) out.add(port);
        return out;
    }

    /** How many recipe operations can be made from what is in the inputs. */
    private static int available(Ports ports, LateRecipe r) {
        long ops = Integer.MAX_VALUE;
        for (int i = 0; i < r.items().length; i++)
            ops = Math.min(ops, count(ports.items, r.items()[i]) / Math.max(1, r.counts()[i]));
        if (!r.fluid().isEmpty())
            ops = Math.min(ops, fluidAmount(ports.fluids, r.fluid()) / r.fluid().getAmount());
        return (int) ops;
    }

    private static long count(List<ItemFluidPortBlockEntity> ports, Ingredient ing) {
        long n = 0;
        for (ItemFluidPortBlockEntity port : ports)
            for (int i = 0; i < port.activeSlots(); i++) {
                ItemStack s = port.getItems().getStackInSlot(i);
                if (!s.isEmpty() && ing.test(s)) n += s.getCount();
            }
        return n;
    }

    /** Sum of fluid {@code like} over all open tanks of all ports (a port has up to four tanks, each with its own fluid). */
    private static long fluidAmount(List<ItemFluidPortBlockEntity> ports, FluidStack like) {
        long n = 0;
        for (ItemFluidPortBlockEntity port : ports)
            for (FluidTank tank : port.tanks())
                if (tank.getFluid().isFluidEqual(like)) n += tank.getFluidAmount();
        return n;
    }

    private static void consume(Ports ports, LateRecipe r, int ops) {
        for (int k = 0; k < r.items().length; k++) {
            long left = (long) r.counts()[k] * ops;
            for (ItemFluidPortBlockEntity port : ports.items)
                for (int i = 0; i < port.activeSlots() && left > 0; i++) {
                    ItemStack s = port.getItems().getStackInSlot(i);
                    if (s.isEmpty() || !r.items()[k].test(s)) continue;
                    left -= port.getItems().extractItem(i, (int) Math.min(left, s.getCount()), false).getCount();
                }
        }
        if (!r.fluid().isEmpty()) {
            int left = r.fluid().getAmount() * ops;
            for (ItemFluidPortBlockEntity port : ports.fluids)
                for (FluidTank tank : port.tanks()) {
                    if (left <= 0) break;
                    if (!tank.getFluid().isFluidEqual(r.fluid())) continue;
                    left -= tank.drain(Math.min(left, tank.getFluidAmount()), IFluidHandler.FluidAction.EXECUTE).getAmount();
                }
        }
    }

    /** How many of {@code ops} operations rolled true with chance {@code chance}. */
    private static int rolls(Level level, int ops, float chance) {
        if (chance >= 1f) return ops;
        if (chance <= 0f) return 0;
        int n = 0;
        for (int i = 0; i < ops; i++) if (level.random.nextFloat() < chance) n++;
        return n;
    }

    /** How many recipe operations fit into the output: by items and by fluid, whichever is tighter. */
    private static int outputRoom(Ports ports, LateRecipe r) {
        long ops = Integer.MAX_VALUE;
        if (!r.result().isEmpty() && !r.byproduct().isEmpty())
            ops = Math.min(ops, pairRoom(ports.outputs, r.result(), r.byproduct()));
        else if (!r.result().isEmpty())
            ops = Math.min(ops, capacity(ports.outputs, r.result()) / Math.max(1, r.result().getCount()));
        else if (!r.byproduct().isEmpty())
            ops = Math.min(ops, capacity(ports.outputs, r.byproduct()) / Math.max(1, r.byproduct().getCount()));
        if (!r.fluidResult().isEmpty())
            ops = Math.min(ops, fluidRoom(ports.fluidOutputs, r.fluidResult()) / r.fluidResult().getAmount());
        return (int) ops;
    }

    /**
     * How many mB of fluid {@code like} fit into the output ports. Each port takes it into its tank holding that fluid,
     * else into its first empty tank (a port never holds one fluid in two tanks), so the port answers itself.
     */
    private static long fluidRoom(List<ItemFluidPortBlockEntity> ports, FluidStack like) {
        long n = 0;
        for (ItemFluidPortBlockEntity port : ports)
            n += port.getFluids().fill(new FluidStack(like, Integer.MAX_VALUE), IFluidHandler.FluidAction.SIMULATE);
        return n;
    }

    /** Fill the output ports in order, each by its tank choice rule. */
    private static void fill(List<ItemFluidPortBlockEntity> ports, FluidStack like, int amount) {
        for (ItemFluidPortBlockEntity port : ports) {
            if (amount <= 0) return;
            amount -= port.getFluids().fill(new FluidStack(like, amount), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /**
     * How many operations with two products fit into the outputs if both drop on every operation.
     * Empty slots are shared between the products, so they cannot be counted separately: we top up matching
     * stacks of each product and split the rest by empty slots. The number of operations is found by binary search.
     */
    private static int pairRoom(List<ItemFluidPortBlockEntity> ports, ItemStack a, ItemStack b) {
        if (ItemStack.isSameItemSameTags(a, b))
            return capacity(ports, a) / Math.max(1, a.getCount() + b.getCount());
        long partialA = 0, partialB = 0;
        int empty = 0;
        for (ItemFluidPortBlockEntity port : ports)
            for (int i = 0; i < port.activeSlots(); i++) {
                ItemStack s = port.getItems().getStackInSlot(i);
                if (s.isEmpty()) empty++;
                else if (ItemStack.isSameItemSameTags(s, a)) partialA += Math.max(0, a.getMaxStackSize() - s.getCount());
                else if (ItemStack.isSameItemSameTags(s, b)) partialB += Math.max(0, b.getMaxStackSize() - s.getCount());
            }
        int maxA = a.getMaxStackSize(), maxB = b.getMaxStackSize(), perA = Math.max(1, a.getCount()), perB = Math.max(1, b.getCount());
        int lo = 0, hi = (int) Math.min(Integer.MAX_VALUE, (partialA + partialB + (long) empty * Math.max(maxA, maxB)));
        while (lo < hi) {
            int mid = (int) (((long) lo + hi + 1) / 2);
            long needA = Math.max(0, (long) mid * perA - partialA), needB = Math.max(0, (long) mid * perB - partialB);
            long slots = (needA + maxA - 1) / maxA + (needB + maxB - 1) / maxB;
            if (slots <= empty) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    /** How many {@code like} fit into all outputs: empty and matching open slots. */
    private static int capacity(List<ItemFluidPortBlockEntity> ports, ItemStack like) {
        long n = 0;
        int max = like.getMaxStackSize();
        for (ItemFluidPortBlockEntity port : ports)
            for (int i = 0; i < port.activeSlots(); i++) {
                ItemStack s = port.getItems().getStackInSlot(i);
                if (s.isEmpty()) n += max;
                else if (ItemStack.isSameItemSameTags(s, like)) n += Math.max(0, max - s.getCount());
            }
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    private static void insert(List<ItemFluidPortBlockEntity> ports, ItemStack like, int amount) {
        int max = like.getMaxStackSize();
        for (ItemFluidPortBlockEntity port : ports) {
            while (amount > 0) {
                int chunk = Math.min(max, amount);
                ItemStack rest = port.insertOutput(like.copyWithCount(chunk), false);
                int placed = chunk - rest.getCount();
                amount -= placed;
                if (placed == 0) break;     // this port is full, move to the next
            }
            if (amount <= 0) return;
        }
    }

    /**
     * Draws up to {@code need} FE from the energy ports and returns how much it drew. A step that the ports can pay at once
     * is paid at once; one larger than what they hold is paid in parts over the following ticks.
     */
    private static long drawEnergy(List<MultiblockEnergyPort> ports, long need) {
        long drawn = 0;
        for (MultiblockEnergyPort e : ports) {
            if (need - drawn <= 0) break;
            drawn += e.drawEnergy((int) Math.min(need - drawn, Integer.MAX_VALUE));
        }
        return drawn;
    }

    private static void setLit(Level level, BlockPos pos, BlockState state, boolean lit) {
        if (state.getValue(LateMachineCoreBlock.LIT) != lit) level.setBlock(pos, state.setValue(LateMachineCoreBlock.LIT, lit), 3);
    }

    // ── GUI ──

    @Override public Component getDisplayName() { return Component.translatable(getBlockState().getBlock().getDescriptionId()); }

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new LateMachineCoreMenu(id, inv, this, data);
    }

    // ── saving ──

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (jobId != null) tag.putString("job", jobId.toString());
        tag.putInt("jobOps", jobOps);
        tag.putInt("progress", progress);
        tag.putInt("maxProgress", maxProgress);
        tag.putLong("energyPerTick", energyPerTick);
        tag.putLong("paid", paid);
        tag.putInt("mode", mode);
        if (!nanites.getStackInSlot(0).isEmpty()) tag.put("nanites", nanites.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        jobId = tag.contains("job") ? ResourceLocation.tryParse(tag.getString("job")) : null;
        job = null;
        jobOps = tag.getInt("jobOps");
        progress = tag.getInt("progress");
        maxProgress = tag.getInt("maxProgress");
        energyPerTick = tag.getLong("energyPerTick");   // an older save wrote an int: getLong reads it too
        paid = tag.getLong("paid");
        mode = tag.getInt("mode");
        if (tag.contains("nanites")) nanites.deserializeNBT(tag.getCompound("nanites"));
    }
}
