package com.jykito.industrialcore.block.entity;
import net.minecraft.core.HolderLookup;

import com.jykito.industrialcore.Config;
import com.jykito.industrialcore.block.custom.ElectromagnetCoreBlock;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.menu.ElectromagnetMenu;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * BE of the electromagnet / accelerator core. The shape is {@link LateMachines#ELECTROMAGNET} «Clear cage», checked by
 * the shared late multiblock pattern and drawn piece by piece once formed, like the late machines
 * ({@link LateMultiblockPattern#syncFrame}); the core's renderer ({@code client.ElectromagnetCoreBER}) draws the moving
 * light, the coil of the inserted tier between the holders and the field.
 * <p>
 * Everything goes in and out through the port blocks in its plinth sockets; neither the core nor the frame exposes
 * anything. Each tick of a formed magnet: energy from the energy ports into the core's buffer, items from the input
 * ports into the eight input slots and fluids into its two tanks, the output slot into the output ports. The coil and
 * Phase Lock go in by hand (the window, or the coil on a holder), as before.
 */
public class ElectromagnetCoreBlockEntity extends BlockEntity implements MenuProvider, LateFrameBlock.FramedCore {

    /** How often the structure is looked at, in ticks (and on the first tick after loading, or when a frame asks). */
    private static final int CHECK_INTERVAL = 20;
    /**
     * The middle of the coil between its holders, where the field shows and the sound comes from, from the middle of the
     * core's block: this many blocks behind the core and above it (the model's coil spins at y 48..80 px over the
     * plinth's foot, two rows behind the core's walkway).
     */
    public static final double FIELD_BACK = 2.0, FIELD_UP = 2.5;


    private boolean formed = false;
    private boolean working = false;   // a recipe runs (LIT: the light runs and the coil turns at full speed)
    /** The last structure check (null until the first one after loading): whether formed, and where the ports stand. */
    @Nullable private LateMultiblockPattern.Result structure;
    private int checkTimer;

    // ── client: the coil's turn, on the renderer's light clock at the spin level (slow idle, full while working) ──
    private float coilTurn;
    private int coilSeen = Integer.MIN_VALUE;

    // ── TEST: client spin-up and sound (smooth spin01 -> field brightness + hum pitch/volume + column passes) ──
    private static final float IDLE_DEG = 1.2f;   // deg/tick idle
    private static final float WORK_DEG = 9.0f;   // deg/tick at full spin
    private static final float SPIN_EASE = 0.03f; // spin-up/spin-down rate (lower = slower build-up)
    private float spin01 = 0f, spin01Prev = 0f;         // 0..1 spin level (client)
    private float spinAngle = 0f, spinAnglePrev = 0f;   // accumulated spin angle for the passes' sound (client; the coil's look turns on coilTick)
    private static final float INSTAB_SPIN = 0.06f;     // +deg/tick per % of instability

    // ── Coil (inserted with RMB on a holder) + instability ──
    // the coil lives in itemHandler, slot COIL_SLOT (10): a single source of truth (GUI slot + holder)
    private float instability = 0f;               // 0..100 %, synced to the client (field/rotation visuals)
    private float throttle = 0f;                  // 0..1 manual power (slider in the GUI); proportional to instability growth + FE usage
    private float effThrottle = 0f;               // effective power: redstone overrides the manual one if there is a signal
    private int   redstonePower = 0;              // input redstone 0..15 -> power
    private int   lastComparatorSignal = 0;       // cached comparator output (notify only on change)
    private int   driftPhase = 0;                 // phase of the resonance target drift (0..DRIFT_PERIOD)
    private float resonanceTarget = 0f;           // current instability target (drifts within the recipe band), synced to the GUI
    private float resonanceCharge = 0f;           // 0..100 resonance charge; full -> x2
    private float cachedCool = 0f;                 // throttle for the expensive column scan (cooling changes slowly)
    private int coolCd = 0;
    private static final float RESPONSE_RATE = 0.08f; // fraction of the gap to the target closed per tick: a soft SYMMETRIC response (no dead zone, but no jerks)
    private static final float POWER_SMOOTH  = 0.2f;  // smoothing of the 16-step redstone power -> the slider does not jump and the loop "hunts" less
    private static final int   PHASE_LOCK_COST = 400; // FE/tick for the Phase Lock auto mode (the window holds the target by itself)
    private static final int QUENCH_RADIUS = 32;       // radius of the split wave at 100%
    // Heated antigrav columns dampen instability (heat -> stability): keep the flow without a quench
    private static final double COLUMN_RADIUS = 16.0;  // help radius from the structure centre
    private static final int    MAX_COLUMNS  = 8;      // cap on the columns' contribution (do not trivialize)
    private static final float  COLUMN_COOL  = 0.05f;  // cooling per tick for a full (100% heat) column
    // Spin-up: a powered magnet with a coil climbs to the instability ceiling of its tier; columns pull it down
    private static final float  BASE_QUENCH     = 50f;  // quench threshold WITHOUT pylons (low -> no high spin without cooling)
    private static final float  QUENCH_PER_COOL = 150f; // pylons raise the quench threshold (cooling = safe instability ceiling)
    // the threshold may rise past 100: instability never exceeds 100, so seven full columns (50 + 7 x 7.5 = 102.5) make
    // even the graviton coil at full power unable to quench; fewer or colder columns leave the risk
    private static final float  MAX_QUENCH      = 110f;
    private static final int    SPIN_UPKEEP = 200;     // FE/tick to sustain the spin at full throttle (proportional to throttle)
    // ── Resonance: drifting target + throttle + charge -> x2 (an active skill instead of a passive band) ──
    private static final int    DRIFT_PERIOD  = 600;   // ticks per target drift cycle (~30s), slower so the auto loop keeps up
    private static final float  RESONANCE_TOL = 3f;    // ±% tolerance: narrow ("percent for percent"), x2 by hand is skill; reliable x2 is the auto-follow upgrade
    private static final float  CHARGE_RISE   = 2.0f;  // charge/tick inside the tolerance (builds faster)
    private static final float  CHARGE_DECAY  = 0.7f;  // charge/tick outside the tolerance (melts lazily, so x2 survives short slips or lag)
    private static final float  RESONANCE_X2  = 85f;   // charge threshold for x2
    // ── Redstone: input = power (0..15), comparator output = resonance error ──
    private static final int    COMP_ON_TARGET = 7;    // 7 = instability exactly on target; >7 overshoot, <7 undershoot
    private static final float  COMP_ERR_SCALE = 3f;   // % of error per comparator step
    // Crafting speed grows with instability -> risk/reward is alive at x1 too (not only for x2)
    private static final float  SPEED_GAIN = 3.0f;     // speed multiplier gain per 100% above the exo gate
    private static final float  SPEED_MAX  = 3.0f;     // speed multiplier cap

    // ── Accelerator machine: 8 inputs (0-7) + output (8) + 2 upgrades (9, 10, locked for now) ──
    private final com.jykito.industrialcore.recipe.CachedRecipe<com.jykito.industrialcore.recipe.AcceleratorRecipe> recipeCache =
            new com.jykito.industrialcore.recipe.CachedRecipe<>();
    private final ItemStackHandler itemHandler = new ItemStackHandler(11) {
        @Override protected void onContentsChanged(int slot) {
            recipeCache.markDirty(); setChanged();
            if (slot == COIL_SLOT) syncMagnet();   // the coil changed (including by dragging in the GUI) -> update the BER/field on the client
        }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot == 8) return false;                            // output is closed
            if (slot == 9) return stack.getItem() == com.jykito.industrialcore.item.ModItems.PHASE_LOCK_UPGRADE.get(); // upgrade slot: Phase Lock only
            if (slot == COIL_SLOT) return stack.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem; // coil slot
            return super.isItemValid(slot, stack);
        }
    };
    public ItemStackHandler getItemHandler() { return itemHandler; }
    /** The slots an input port feeds, in this order: the eight inputs (never the output, Phase Lock or the coil). */
    private static final int[] PORT_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7};

    // intake per energy port and tick as a cable had into the core: 20 000 FE
    // takes as much as fits each tick (it was 20 000 a call): the heaviest recipe at full speed with a graviton coil
    // draws up to about 960 000 FE a tick, so the whole buffer may be refilled every tick
    private final MachineEnergy energyStorage = MachineEnergy.consumer(1_000_000, 1_000_000);

    // 2 tanks, both input (filled from the input ports, never drained)
    public final FluidTank tankA = new FluidTank(16_000) {
        @Override protected void onContentsChanged() {
            setChanged();
            if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    };
    public final FluidTank tankB = new FluidTank(16_000) {
        @Override protected void onContentsChanged() {
            setChanged();
            if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    };
    private final IFluidHandler combinedFluidHandler = new IFluidHandler() {
        @Override public int getTanks() { return 2; }
        @Override public @NotNull FluidStack getFluidInTank(int tank) { return tank == 0 ? tankA.getFluid() : tankB.getFluid(); }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? tankA.getCapacity() : tankB.getCapacity(); }
        @Override public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return true; }
        @Override public int fill(FluidStack resource, FluidAction action) {
            int f = tankA.fill(resource, action);
            if (f < resource.getAmount()) {
                FluidStack rest = resource.copy(); rest.shrink(f);
                f += tankB.fill(rest, action);
            }
            return f;
        }
        @Override public @NotNull FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override public @NotNull FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
    };

    private final ContainerData data;
    private float progress = 0f;      // float for a smooth speed proportional to instability
    private int maxProgress = 1;

    public ElectromagnetCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ELECTROMAGNET_CORE_BE.get(), pos, state);
        this.data = new ContainerData() {
            @Override public int get(int i) {
                return switch (i) {
                    case 0 -> (int) progress;
                    case 1 -> maxProgress;
                    case 2 -> energyStorage.getEnergyStored() & 0xFFFF;
                    case 3 -> (energyStorage.getEnergyStored() >> 16) & 0xFFFF;
                    case 4 -> energyStorage.getMaxEnergyStored() & 0xFFFF;
                    case 5 -> (energyStorage.getMaxEnergyStored() >> 16) & 0xFFFF;
                    case 6 -> (int) instability;        // 0..100 %, readability in the GUI
                    case 7 -> working ? 1 : 0;
                    case 8 -> inBandNow ? 1 : 0;        // resonance charge full -> x2 (indicator in the GUI)
                    case 9 -> (int) resonanceTarget;    // 0..100 drifting resonance target
                    case 10 -> (int) resonanceCharge;   // 0..100 resonance charge
                    case 11 -> (int) (effThrottle * 100f); // 0..100 effective power (redstone/slider)
                    default -> 0;
                };
            }
            @Override public void set(int i, int v) { if (i == 0) progress = v; else if (i == 1) maxProgress = v; }
            @Override public int getCount() { return 12; }
        };
    }

    public boolean isWorking() { return working; }

    /** Look at the structure on the next tick: a frame asks when a block of the magnet changed. */
    @Override
    public void requestCheck() { checkTimer = CHECK_INTERVAL; }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide()) return;

        // the structure: on the first tick after loading (the ports must be known at once), then once a second or when
        // a frame asks; formed, the magnet is drawn piece by piece (its frames), else it shows its blocks again
        if (structure == null || ++checkTimer >= CHECK_INTERVAL) {
            checkTimer = 0;
            state = checkStructure(level, pos, state);
        }

        if (formed) {
            pumpPorts(level);             // energy, items and fluids in, the output out (the ports only)
            redstonePower = level.getBestNeighborSignal(pos);                  // redstone input -> power
            if (redstonePower > 0) effThrottle += (redstonePower / 15f - effThrottle) * POWER_SMOOTH; // smooth the redstone steps (no jumping)
            else effThrottle = throttle;                                       // manual slider: immediately
            tickInstability(level, pos);  // spin-up and columns first -> fresh instability
            tickProcessing(level);        // craft on fresh instability: exo gate + resonance x2
            updateComparator(level, pos); // redstone output: resonance error
        } else {
            working = false;
        }
        // the state as the world has it now (the check, the quench and the crafts may have changed it)
        BlockState now = level.getBlockState(pos);
        if (now.getBlock() instanceof ElectromagnetCoreBlock)
            MachineLit.tick(this, level, pos, now, ElectromagnetCoreBlock.LIT, formed && working);
    }

    /**
     * One look at the structure. A magnet that is not formed forms facing any of the four ways, as it always did: when
     * the shape stands complete round the core another way, the core turns to it. Returns the core's state afterwards.
     */
    private BlockState checkStructure(Level level, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(ElectromagnetCoreBlock.FACING);
        LateMultiblockPattern.Result r = LateMachines.ELECTROMAGNET.validate(level, pos, facing);
        if (!r.formed() && !formed) {
            for (Direction f : Direction.Plane.HORIZONTAL) {
                if (f == facing) continue;
                LateMultiblockPattern.Result other = LateMachines.ELECTROMAGNET.validate(level, pos, f);
                if (!other.formed()) continue;
                r = other;
                state = state.setValue(ElectromagnetCoreBlock.FACING, f);
                level.setBlock(pos, state, 3);
                break;
            }
        }
        structure = r;
        if (r.formed() != formed) {
            formed = r.formed();
            if (formed)
                com.jykito.industrialcore.advancement.VoltexEventTrigger.award(level, pos, 16,
                        com.jykito.industrialcore.advancement.VoltexEventTrigger.MAGNET_FORMED);
            setChanged();
        }
        return LateMachines.ELECTROMAGNET.syncFrame(level, pos, state, formed);
    }

    /** The core is being broken: the magnet's frames turn back into its blocks and the hidden ports show again. */
    public void dismantle(Level level) {
        LateMachines.ELECTROMAGNET.syncFrame(level, worldPosition, getBlockState(), false);
    }

    /**
     * What keeps the magnet from forming, as a chat line, or null if it is formed: the first block out of place (the
     * structural block or, in a holder's place, the coil holder), else the kind of port it still lacks. A fresh check
     * facing the core's way, not the last one of the tick.
     */
    @Nullable
    public MutableComponent firstMismatch(Level level, BlockPos pos, BlockState state) {
        LateMultiblockPattern.Result r = LateMachines.ELECTROMAGNET.validate(level, pos, state.getValue(ElectromagnetCoreBlock.FACING));
        BlockPos at = r.at();
        return switch (r.problem()) {
            case NONE -> null;
            case WRONG_BLOCK -> Component.translatable("msg.industrial_core.electromagnet.missing", Component.empty()
                    .append(r.expected() == LateMultiblockPattern.Cell.FIXED ? com.jykito.industrialcore.block.ModBlocks.COIL_HOLDER.get().getName()
                            : com.jykito.industrialcore.block.ModBlocks.STRUCTURAL_BLOCK.get().getName())
                    .append(" @ " + at.getX() + ", " + at.getY() + ", " + at.getZ()));
            case NO_INPUT -> Component.translatable("gui.industrial_core.late_core.no_input");
            case NO_OUTPUT -> Component.translatable("gui.industrial_core.late_core.no_output");
            case NO_ENERGY -> Component.translatable("gui.industrial_core.late_core.no_energy");
            case NO_HEAT -> Component.translatable("gui.industrial_core.late_core.no_heat");
            case CHEMICAL_PORT -> Component.translatable("gui.industrial_core.late_core.chemical_port", at.getX(), at.getY(), at.getZ());
            case DUPLICATE_UPGRADE -> Component.translatable("gui.industrial_core.late_core.duplicate_upgrade", at.getX(), at.getY(), at.getZ());
        };
    }

    // ── ports ──

    /**
     * The exchange with the ports of a formed magnet, once a tick: energy into the core's buffer (each energy port as
     * much as the core took from a cable, 20 000 FE a tick), items from the input ports into the eight input slots and
     * fluids into the two tanks, the output slot into the output ports.
     */
    private void pumpPorts(Level level) {
        if (structure == null) return;
        // energy: the core keeps its own buffer, the window shows it
        for (BlockPos p : structure.energy()) {
            if (!(level.getBlockEntity(p) instanceof EnergyPortBlockEntity port)) continue;
            int take = energyStorage.receiveEnergy(port.getEnergy().getEnergyStored(), true);
            if (take <= 0) continue;
            port.getEnergy().consumeEnergy(take);
            port.setChanged();
            energyStorage.receiveEnergy(take, false);
            setChanged();
        }
        for (BlockPos p : structure.inputs()) {
            if (!(level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port)) continue;
            port.linkCore(worldPosition);   // the pattern port is labelled in the AE2 terminal with this magnet's name
            if (port.acceptsItems()) pullItems(port);
            if (port.acceptsFluids()) pullFluids(port);
        }
        for (BlockPos p : structure.outputs()) {
            if (!(level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port)) continue;
            port.linkCore(worldPosition);
            if (port.acceptsItems()) pushOutput(port);
        }
    }

    /** Items of an input port into the input slots 0..7, each into the first slot that takes it. */
    private void pullItems(ItemFluidPortBlockEntity port) {
        ItemStackHandler from = port.getItems();
        for (int i = 0; i < port.activeSlots(); i++) {
            for (int slot : PORT_SLOTS) {
                ItemStack s = from.getStackInSlot(i);
                if (s.isEmpty()) break;
                int moved = s.getCount() - itemHandler.insertItem(slot, s.copy(), true).getCount();
                if (moved <= 0) continue;
                itemHandler.insertItem(slot, from.extractItem(i, moved, false), false);
            }
        }
    }

    /** Fluids of an input port into the two tanks, the first one first (any fluid, as from a pipe). */
    private void pullFluids(ItemFluidPortBlockEntity port) {
        for (FluidTank t : port.tanks()) {
            if (t.isEmpty()) continue;
            int room = combinedFluidHandler.fill(t.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
            if (room <= 0) continue;
            combinedFluidHandler.fill(t.drain(room, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** The output slot into an output port, as much as fits. */
    private void pushOutput(ItemFluidPortBlockEntity port) {
        ItemStack out = itemHandler.getStackInSlot(8);
        if (out.isEmpty()) return;
        int moved = out.getCount() - port.insertOutput(out.copy(), true).getCount();
        if (moved > 0) port.insertOutput(itemHandler.extractItem(8, moved, false), false);
    }

    // ── Coil + instability ──

    public float getInstability() { return instability; }
    /** Spin-up throttle 0..1, set by the player (MagnetThrottlePacket). */
    public void setThrottle(float t) { throttle = Mth.clamp(t, 0f, 1f); setChanged(); }
    public float getThrottle() { return throttle; }
    public float getResonanceTarget() { return resonanceTarget; }
    public float getResonanceCharge() { return resonanceCharge; }
    // The coil lives in slot 10 of itemHandler, a single source of truth: the GUI slot and the holder write here, all logic reads from here.
    private static final int COIL_SLOT = 10;
    public ItemStack getCoil() { return itemHandler.getStackInSlot(COIL_SLOT); }
    public int getCoilTier() {
        return getCoil().getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem m ? m.getTier() : 0;
    }
    private float coilSpinMult() {
        return getCoil().getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem m ? m.getSpinMult() : 1f;
    }

    /** Puts the coil (1 item) into the slot if the slot is empty and it is a coil. */
    public boolean installCoil(ItemStack stack) {
        if (!getCoil().isEmpty() || !(stack.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem)) return false;
        itemHandler.setStackInSlot(COIL_SLOT, stack.copyWithCount(1));   // onContentsChanged → markDirty + syncMagnet
        return true;
    }
    /** Takes the coil out of the slot, returns the removed stack (or EMPTY). */
    public ItemStack removeCoil() {
        ItemStack out = getCoil();
        if (out.isEmpty()) return ItemStack.EMPTY;
        itemHandler.setStackInSlot(COIL_SLOT, ItemStack.EMPTY);
        instability = 0f;                                               // no coil -> reset instability
        return out;
    }
    private void syncMagnet() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** TEST drive: under load (redstone) with a coil instability rises (x tier), idle it falls; 100% -> quench. */
    private void tickInstability(Level level, BlockPos pos) {
        float prev = instability;
        int tier = getCoilTier();
        float ceiling = tierCeiling(tier);
        if (--coolCd <= 0) { coolCd = 5; cachedCool = columnCooling(level); } // expensive O(columns) scan once every 5 ticks
        float cool = cachedCool;
        float quenchThreshold = Mth.clamp(BASE_QUENCH + cool * QUENCH_PER_COOL, BASE_QUENCH, MAX_QUENCH); // pylons = safe instability ceiling
        driftPhase = (driftPhase + 1) % DRIFT_PERIOD;                                          // the resonance target drifts while formed
        // Phase Lock: the module in the upgrade slot holds the window on target by itself -> reliable x2 (but not above the safe ceiling)
        boolean phaseLock = itemHandler.getStackInSlot(9).getItem() == com.jykito.industrialcore.item.ModItems.PHASE_LOCK_UPGRADE.get();
        if (phaseLock && tier > 0 && resonanceTarget > 0f && energyStorage.getEnergyStored() >= PHASE_LOCK_COST) {
            energyStorage.consumeEnergy(PHASE_LOCK_COST);
            instability = Math.min(resonanceTarget, quenchThreshold - 1f);                     // sticks to the target, but not into a quench (without pylons it will not reach the band)
            if (Math.abs(instability - resonanceTarget) <= RESONANCE_TOL) resonanceCharge = 100f; // reached the target -> reliable x2
        } else {
            int upkeep = (int) (SPIN_UPKEEP * effThrottle);                                    // usage proportional to power (redstone/slider)
            boolean powered = tier > 0 && effThrottle > 0f && energyStorage.getEnergyStored() >= upkeep;
            float eq;                                                                          // instability "target": where power pulls it
            if (powered) {
                energyStorage.consumeEnergy(upkeep);
                eq = ceiling * effThrottle;                                                    // power sets the target linearly (the reach ceiling comes from the coil)
            } else {
                eq = 0f;                                                                       // no power / coil -> tends to 0
            }
            instability = Mth.clamp(instability + (eq - instability) * RESPONSE_RATE, 0f, 100f); // soft symmetric response, the window follows the power
        }
        if (instability >= quenchThreshold) {
            com.jykito.industrialcore.magnet.MagnetQuench.start((net.minecraft.server.level.ServerLevel) level, center(), QUENCH_RADIUS);
            instability = 0f;
            return;
        }
        if ((int) instability != (int) prev) // sync to the client when the whole % changes -> field/rotation visuals
            level.sendBlockUpdated(pos, getBlockState(), getBlockState(), 3);
    }

    /** Instability ceiling by coil tier: a higher coil goes deeper into the exo mode (closer to a quench). */
    private static float tierCeiling(int tier) {
        return switch (tier) { case 3 -> 105f; case 2 -> 80f; case 1 -> 45f; default -> 0f; };
    }

    /** Total cooling from active antigrav columns in the radius (x each one's heat fraction, cap MAX_COLUMNS). */
    private float columnCooling(Level level) {
        if (AntigravColumnBlockEntity.COLUMNS.isEmpty()) return 0f;
        net.minecraft.world.phys.Vec3 c = center();
        double r2 = COLUMN_RADIUS * COLUMN_RADIUS;
        float sum = 0f; int n = 0;
        for (var col : AntigravColumnBlockEntity.COLUMNS) {
            if (col.getLevel() != level || col.isRemoved() || !col.isActive()) continue;
            double dx = col.getBlockPos().getX() + 0.5 - c.x;
            double dy = col.getBlockPos().getY() + 0.5 - c.y;
            double dz = col.getBlockPos().getZ() + 0.5 - c.z;
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            col.markEngaged();                    // visual: the column works for the magnet
            sum += col.getHeatFraction();
            if (++n >= MAX_COLUMNS) break;
        }
        return sum * COLUMN_COOL;
    }

    // ── Processing (assembly/collision: 1-8 shared inputs -> output; exo gate + x2 in the instability band) ──
    private boolean inBandNow = false; // the current craft runs in the optimal band -> x2 (indicator/logic)

    private ItemStack[] inputSlots() {
        ItemStack[] s = new ItemStack[8];
        for (int i = 0; i < 8; i++) s[i] = itemHandler.getStackInSlot(i);
        return s;
    }

    private com.jykito.industrialcore.recipe.AcceleratorRecipe findRecipe(Level level) {
        return recipeCache.get(() -> {
            ItemStack[] slots = inputSlots();
            int tier = getCoilTier();
            for (com.jykito.industrialcore.recipe.AcceleratorRecipe r :
                    com.jykito.industrialcore.recipe.RecipeLookup.all(level, com.jykito.industrialcore.recipe.ModRecipes.ACCELERATING_TYPE.get())) {
                if (tier >= r.getMinTier() && r.matches(slots)) return r;
            }
            return null;
        });
    }

    private boolean outputFits(ItemStack result, int mult) {
        int add = result.getCount() * mult;
        ItemStack cur = itemHandler.getStackInSlot(8);
        if (cur.isEmpty()) return add <= result.getMaxStackSize();
        return ItemStack.isSameItemSameComponents(cur, result) && cur.getCount() + add <= cur.getMaxStackSize();
    }

    private void tickProcessing(Level level) {
        boolean was = working;
        working = false; inBandNow = false;
        int tier = getCoilTier();
        var recipe = (tier == 0) ? null : findRecipe(level);
        updateResonance(recipe);                                                         // target and charge always run (between crafts too)
        if (recipe == null || tier < recipe.getMinTier() || !outputFits(recipe.getResult(), 1)) {
            progress = 0; maxProgress = 1; if (was) syncMagnet(); return;                // no recipe / output full
        }
        if (instability < recipe.getMinInstab()) { if (was) syncMagnet(); return; }      // exo gate: wait for spin-up
        maxProgress = Math.max(1, recipe.getProcessingTime());
        float speed = craftSpeed(recipe);                                                // crafting speed proportional to instability (higher = faster)
        int energy = Math.max(1, (int) (recipe.getEnergyPerTick() * speed));             // faster -> more FE/tick (total per craft about the same)
        if (energyStorage.getEnergyStored() < energy) { if (was) syncMagnet(); return; } // low energy: pause
        working = true;
        inBandNow = resonanceCharge >= RESONANCE_X2;                                     // resonance charge full -> x2 indicator
        energyStorage.consumeEnergy(energy);
        progress += speed;
        if (progress >= maxProgress) { craft(recipe); progress = 0; }
        if (was != working) syncMagnet();
    }

    /** Crafting speed proportional to instability: x1 at the exo gate, faster towards the ceiling (capped). Instability matters even without x2. */
    private float craftSpeed(com.jykito.industrialcore.recipe.AcceleratorRecipe recipe) {
        float over = Math.max(0f, instability - recipe.getMinInstab());
        float instabFactor = Math.min(SPEED_MAX, 1f + SPEED_GAIN * over / 100f);
        float coilBase = getCoil().getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem m ? m.getCraftSpeed() : 1f;
        return coilBase * instabFactor;                                                        // coil = engine (base), instability = boost
    }

    /** Drift of the resonance target within the recipe band [bandLo,bandHi] + charge build-up/decay by how well instability hits it. */
    private void updateResonance(com.jykito.industrialcore.recipe.AcceleratorRecipe recipe) {
        float lo = recipe == null ? 0f : recipe.getBandLo();
        float hi = recipe == null ? 0f : recipe.getBandHi();
        if (hi <= lo) {                                                                  // recipe without a band -> resonance impossible
            resonanceTarget = 0f;
            resonanceCharge = Math.max(0f, resonanceCharge - CHARGE_DECAY);
            return;
        }
        float f = 0.5f - 0.5f * Mth.cos((float) (2.0 * Math.PI * driftPhase / DRIFT_PERIOD)); // 0..1..0 smoothly
        resonanceTarget = lo + (hi - lo) * f;
        boolean inTol = Math.abs(instability - resonanceTarget) <= RESONANCE_TOL;
        resonanceCharge = Mth.clamp(resonanceCharge + (inTol ? CHARGE_RISE : -CHARGE_DECAY), 0f, 100f);
    }

    /** Comparator output: resonance error. 7 = instability on target, >7 overshoot, <7 undershoot, 0 = no target. */
    public int getComparatorSignal() {
        if (resonanceTarget <= 0f) return 0;                                              // 0 is reserved for "no target"
        return Mth.clamp(COMP_ON_TARGET + Math.round((instability - resonanceTarget) / COMP_ERR_SCALE), 1, 15);
    }

    /** Notify comparators only when the step changes (not every tick). */
    private void updateComparator(Level level, BlockPos pos) {
        int comp = getComparatorSignal();
        if (comp != lastComparatorSignal) {
            lastComparatorSignal = comp;
            level.updateNeighbourForOutputSignal(pos, getBlockState().getBlock());
        }
    }

    private void craft(com.jykito.industrialcore.recipe.AcceleratorRecipe recipe) {
        // input consumption: each ingredient gets its own slot 0-7 (greedy matching, as in matches)
        ItemStack[] slots = inputSlots();
        boolean[] used = new boolean[8];
        var ing = recipe.getInputs(); int[] cnt = recipe.getCounts();
        for (int i = 0; i < ing.length; i++) {
            for (int j = 0; j < 8; j++) {
                if (used[j]) continue;
                if (ing[i].test(slots[j]) && slots[j].getCount() >= cnt[i]) { itemHandler.extractItem(j, cnt[i], false); used[j] = true; break; }
            }
        }
        // x2 if the instability band is held at completion and the output has room
        int mult = (resonanceCharge >= RESONANCE_X2 && outputFits(recipe.getResult(), 2)) ? 2 : 1; // x2 only for held resonance
        if (mult == 2)
            com.jykito.industrialcore.advancement.VoltexEventTrigger.award(level, worldPosition, 32,
                    com.jykito.industrialcore.advancement.VoltexEventTrigger.MAGNET_RESONANCE);
        ItemStack out = recipe.getResult().copy();
        out.setCount(out.getCount() * mult);
        ItemStack cur = itemHandler.getStackInSlot(8);
        if (cur.isEmpty()) itemHandler.setStackInSlot(8, out);
        else cur.grow(out.getCount());
        setChanged();
    }

    // ── TEST: client spin-up + sound ──

    public float getSpinLevel() { return spin01; }

    /**
     * Client: the light tick the coil stands at, for the renderer's coil groups. It follows the renderer's light clock
     * {@code tick} at the spin level, as the old magnet did: about a third of the speed with a coil and no recipe, full
     * speed while a recipe runs, easing between the two with the hum ({@link #spin01}). Without a coil it eases to a
     * stop and keeps the frame it stopped on.
     */
    public int coilTick(int tick) {
        if (coilSeen != Integer.MIN_VALUE && tick > coilSeen) coilTurn += (tick - coilSeen) * spin01;
        coilSeen = tick;
        return (int) coilTurn;
    }

    /**
     * Structure centre, the middle of the coil (where the field shows and the sound comes from): {@link #FIELD_BACK}
     * behind the core, {@link #FIELD_UP} above the middle of its block.
     */
    private net.minecraft.world.phys.Vec3 center() {
        Direction back = getBlockState().getValue(ElectromagnetCoreBlock.FACING).getOpposite();
        return new net.minecraft.world.phys.Vec3(
                worldPosition.getX() + 0.5 + back.getStepX() * FIELD_BACK,
                worldPosition.getY() + 0.5 + FIELD_UP,
                worldPosition.getZ() + 0.5 + back.getStepZ() * FIELD_BACK);
    }

    /**
     * Client tick: smooth spin-up/spin-down (spin01: the hum and the field's brightness), the spin angle for the sound:
     * a looping hum with pitch/volume by speed, a whoosh on every column pass (every 90°), powerup at the start.
     * The coil's look turns on its own clock ({@link #coilTick}).
     */
    public void clientTick(Level level, BlockPos pos, BlockState state) {
        if (!state.getValue(ElectromagnetCoreBlock.FORMED)) { spin01 = spin01Prev = 0f; return; }
        boolean hasCoil = getCoilTier() > 0;
        // no coil -> silent; coil + idle -> low; working -> full; instability speeds it up
        float target = !hasCoil ? 0f : (isWorking() ? 1f : 0.30f);
        spin01Prev = spin01;
        spin01 += (target - spin01) * SPIN_EASE;
        float speed = Mth.lerp(spin01, 0f, WORK_DEG) * coilSpinMult() + instability * INSTAB_SPIN;
        spinAnglePrev = spinAngle;
        spinAngle = (spinAngle + speed) % 360f;

        com.jykito.industrialcore.client.MagnetSoundClient.ensureHum(this); // looping hum (client-only class)

        if (spin01 > 0.2f && spin01Prev <= 0.2f) {            // spin-up start -> powerup
            net.minecraft.world.phys.Vec3 c = center();
            level.playLocalSound(c.x, c.y, c.z, com.jykito.industrialcore.sound.ModSounds.MAGNET_POWERUP.get(),
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.9f * (float) Config.soundVolume, 1.0f, false);
        }
        int q = (int) (spinAngle / 90f) & 3, qp = (int) (spinAnglePrev / 90f) & 3;
        if (q != qp) {                                        // a column passed the nearest point -> pass
            net.minecraft.world.phys.Vec3 c = center();
            level.playLocalSound(c.x, c.y, c.z, com.jykito.industrialcore.sound.ModSounds.MAGNET_WHOOSH.get(),
                    net.minecraft.sounds.SoundSource.BLOCKS,
                    (0.30f + 0.60f * spin01) * (float) Config.soundVolume, 0.80f + 0.35f * spin01, false);
        }
    }

    // ── Menu / client sync (tank fluids are drawn from the BE) ──
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public Component getDisplayName() { return Component.translatable("block.industrial_core.electromagnet_core"); }

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new ElectromagnetMenu(id, inv, this, this.data);
    }

    @Override
    public void onLoad() {
        super.onLoad();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("formed", formed);
        tag.put("inventory", itemHandler.serializeNBT(registries));
        tag.putInt("energy", energyStorage.getEnergyStored());
        tag.put("tankA", tankA.writeToNBT(registries, new CompoundTag()));
        tag.put("tankB", tankB.writeToNBT(registries, new CompoundTag()));
        tag.putInt("progress", (int) progress);
        tag.putFloat("instability", instability);
        tag.putFloat("throttle", throttle);
        tag.putBoolean("working", working);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        formed = tag.getBoolean("formed");
        itemHandler.deserializeNBT(registries, tag.getCompound("inventory"));
        energyStorage.setEnergy(tag.getInt("energy"));
        tankA.readFromNBT(registries, tag.getCompound("tankA"));
        tankB.readFromNBT(registries, tag.getCompound("tankB"));
        progress = tag.getInt("progress");
        // migration of old saves: the coil used to be stored in "coil", move it to slot COIL_SLOT
        if (tag.contains("coil") && getCoil().isEmpty()) {
            ItemStack legacy = ItemStack.parseOptional(registries, tag.getCompound("coil"));
            if (!legacy.isEmpty()) itemHandler.setStackInSlot(COIL_SLOT, legacy);
        }
        instability = tag.getFloat("instability");
        throttle = tag.getFloat("throttle");
        working = tag.getBoolean("working");
    }

    /** Broken core: the inputs, the output, Phase Lock and the coil fall out (they used to be lost). */
    public void dropContents() {
        if (level == null || level.isClientSide()) return;
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack s = itemHandler.getStackInSlot(i);
            if (!s.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), s);
        }
    }
}
