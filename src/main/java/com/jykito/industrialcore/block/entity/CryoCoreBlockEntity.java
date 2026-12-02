package com.jykito.industrialcore.block.entity;
import com.jykito.industrialcore.api.MultiblockEnergyPort;
import com.jykito.industrialcore.block.ModBlocks;

import com.jykito.industrialcore.block.custom.CryoCoreBlock;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.energy.MachineEnergy;
import com.jykito.industrialcore.fluid.ModFluids;
import com.jykito.industrialcore.item.ModItems;
import com.jykito.industrialcore.item.custom.DepthModuleItem;
import com.jykito.industrialcore.menu.CryoChamberMenu;
import com.jykito.industrialcore.recipe.CachedRecipe;
import com.jykito.industrialcore.recipe.CryoRecipe;
import com.jykito.industrialcore.recipe.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Cryo chamber core.
 *
 * <h2>The point</h2>
 * Heat here is <b>fuel</b>, not a by-product: the absorption principle, like gas refrigerators.
 * The chain is {@code FE -> thermal station -> heat -> heat pipes -> cryo chamber -> cold}.
 * <p>
 * The chamber is not a machine but an <b>installation</b>. It accumulates {@link #depth DEPTH}, and depth is
 * the real resource: it builds up over minutes of steady supply and is lost faster than it grows.
 * That is why the chamber is never switched off.
 *
 * <h2>How depth is computed</h2>
 * Every tick the heat ports are emptied and what they held is read as the inflow for that tick. Inflow
 * above the current depth makes depth grow, below makes it fall. Equilibrium is exactly where
 * depth equals inflow, so the stage table reads directly in "heat per tick".
 * <p>
 * Emptying the ports also keeps them empty, and a heat pipe pumps into a consumer by free
 * space; if a port stayed full, the supply would choke.
 *
 * <h2>Ports</h2>
 * The shape is {@link LateMachines#CRYO_CHAMBER}, checked by the shared late multiblock pattern and drawn piece by piece
 * once formed, like the late machines ({@link LateMultiblockPattern#syncFrame}). Everything goes in and out through the
 * port blocks in its plinth sockets; neither the core nor the casing exposes anything. Each tick of a formed chamber:
 * heat from all heat ports, energy from the energy ports into the core's buffer, items from the input ports into the
 * slots by the slot rules (input, rods, depth module), coolant from them into the coolant tank; the output slot and
 * both out tanks (product first, then spent coolant) into the output ports.
 *
 * <h2>No failure on purpose</h2>
 * A supply drop just pauses the work, progress is kept. A penalty for interruption
 * (losing the batch, cracking panels) was discussed and <b>rejected</b>: explosions are already taken by the magnet
 * quench, and a second failure of the same kind would make all the mod's multiblocks feel alike.
 * Do not bring it back.
 */
public class CryoCoreBlockEntity extends BlockEntity implements MenuProvider, LateFrameBlock.FramedCore {

    private static final int CHECK_INTERVAL = 20;

    // ---- slots ----
    private static final int SLOT_INPUT = 0, SLOT_OUTPUT = 1, SLOT_ROD_FIRST = 2, SLOT_ROD_LAST = 4;
    /** Depth module: permission to go deeper. Not consumed, a higher one overrides a lower one. */
    private static final int SLOT_MODULE = 5;
    /** The slots the input ports fill, in the order an item tries them: every slot but the output. */
    private static final int[] PORT_SLOTS = {SLOT_INPUT, 2, 3, 4, SLOT_MODULE};

    // ---- stages: depth threshold and coolant usage per tick ----
    /**
     * The thresholds are tied to what can actually be delivered. A full thermal station tower on cryogenic
     * heat exchangers gives 1920 heat per tick, and its throughput with fifteen radiators is 1900.
     * Both limits meet almost at one point, so the top stage sits at 1800: the endgame is
     * a finished tower, not "place a second station".
     */
    private static final int[] STAGE_DEPTH   = {200, 800, 1800};
    private static final int[] STAGE_COOLANT = { 10,  40,  120};
    public  static final int MAX_DEPTH = 1800;

    /** Depth grows by one per tick and is lost three times faster: a supply failure must be costly. */
    private static final int DEPTH_RISE = 1, DEPTH_FALL = 3;

    private static final int TANK_CAP = 8000;
    private static final int ENERGY_CAPACITY = 200_000;
    /** The most heat the chamber takes in one tick, from all its heat ports together. */
    private static final int MAX_HEAT = 20_000;

    /**
     * How much wear accumulates per one point of rod durability. The accumulation itself goes with the square
     * of the stage, so depth is the price: a T1 rod on the third stage lasts about four minutes,
     * and on the first one for hours.
     */
    private static final int WEAR_PER_POINT = 40;

    private final CachedRecipe<CryoRecipe> recipeCache = new CachedRecipe<>();

    private final ItemStackHandler itemHandler = new ItemStackHandler(6) {
        @Override protected void onContentsChanged(int slot) { recipeCache.markDirty(); setChanged(); }
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            // Output is ALLOWED here on purpose: the machine puts the result through this same storage, and blocking
            // it at the storage level would silently eat the finished item. Hands and the input ports cannot
            // put into it; that is caught in the menu (mayPlace) and in the port pump (PORT_SLOTS).
            return switch (slot) {
                case SLOT_INPUT, SLOT_OUTPUT -> !isRod(stack) && !(stack.getItem() instanceof DepthModuleItem);
                case SLOT_MODULE             -> stack.getItem() instanceof DepthModuleItem;
                default                      -> isRod(stack);
            };
        }
    };

    private static boolean isRod(ItemStack s) {
        return s.getItem() == ModItems.CRYO_ROD.get()
            || s.getItem() == ModItems.CRYO_ROD_T2.get()
            || s.getItem() == ModItems.CRYO_ROD_T3.get();
    }

    /** The rod speeds up the work, the better the rod the more. */
    private static float rodBonus(ItemStack s) {
        if (s.getItem() == ModItems.CRYO_ROD_T3.get()) return 1.00f;
        if (s.getItem() == ModItems.CRYO_ROD_T2.get()) return 0.50f;
        if (s.getItem() == ModItems.CRYO_ROD.get())    return 0.25f;
        return 0f;
    }

    public ItemStackHandler getItemHandler() { return itemHandler; }

    private final MachineEnergy energyStorage = MachineEnergy.consumer(ENERGY_CAPACITY, ENERGY_CAPACITY);

    /** Coolant in. */
    public final FluidTank coolantTank = new FluidTank(TANK_CAP,
            fs -> fs.getFluid() == ModFluids.SOURCE_COOLANT.get()) {
        @Override protected void onContentsChanged() { markTankChanged(); }
    };
    /** Spent coolant out; the enricher refreshes it (enrich/coolant_regen: spent coolant + lapis dust). */
    public final FluidTank hotTank = new FluidTank(TANK_CAP) {
        @Override protected void onContentsChanged() { markTankChanged(); }
    };
    /** Liquid product: the third stage gives superfluid condensate. */
    public final FluidTank productTank = new FluidTank(TANK_CAP) {
        @Override protected void onContentsChanged() { markTankChanged(); }
    };

    private void markTankChanged() {
        recipeCache.markDirty();
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---- heat ----
    /** Inflow of the previous tick: what the player sees and what sets the depth. */
    private int heatInflow = 0;

    // ---- state ----
    /** The last structure check (null until the first one after loading): whether formed, and where the ports stand. */
    @Nullable private LateMultiblockPattern.Result structure;
    private int checkTimer = 0;
    private boolean formed = false;
    /** Stage of the previous tick, only for the advancement (not saved). */
    private int lastStage = 0;
    private int depth = 0;
    private int progress = 0;
    private int maxProgress = 400;
    private int rodWear = 0;
    /** The stage the current recipe needs, 0 while no recipe fits: the window shows its depth as the target. */
    private int requiredStage = 0;

    /** Window data: progress, energy, depth, inflow, formed, the module's cap, the recipe's stage. */
    public static final int DATA_COUNT = 11;
    protected final ContainerData data;

    public CryoCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRYO_CORE_BE.get(), pos, state);
        this.data = new ContainerData() {
            @Override
            public int get(int i) {
                return switch (i) {
                    case 0 -> progress;
                    case 1 -> maxProgress;
                    case 2 -> energyStorage.getEnergyStored() & 0xFFFF;
                    case 3 -> (energyStorage.getEnergyStored() >> 16) & 0xFFFF;
                    case 4 -> energyStorage.getMaxEnergyStored() & 0xFFFF;
                    case 5 -> (energyStorage.getMaxEnergyStored() >> 16) & 0xFFFF;
                    case 6 -> depth;
                    case 7 -> heatInflow;
                    case 8 -> formed ? 1 : 0;
                    case 9 -> allowedStage();
                    case 10 -> requiredStage;
                    default -> 0;
                };
            }
            @Override
            public void set(int i, int v) {
                switch (i) {
                    case 0 -> progress = v;
                    case 1 -> maxProgress = v;
                    case 6 -> depth = v;
                    case 7 -> heatInflow = v;
                    case 8 -> formed = v != 0;
                    case 10 -> requiredStage = v;
                    default -> { }
                }
            }
            @Override public int getCount() { return DATA_COUNT; }
        };
    }

    public boolean isFormed()  { return formed; }
    public int getDepth()      { return depth; }
    public int getHeatInflow() { return heatInflow; }

    /**
     * Stage by current depth: 0 means the chamber cannot do anything yet. On the client it is the depth of the last
     * update (sent with every tank change, so every working tick): the towers of the formed chamber light up by it.
     */
    public int getStage() { return stageFor(depth); }

    /** Up to which stage the inserted module allows. Without a module, only the first. */
    public int allowedStage() {
        ItemStack m = itemHandler.getStackInSlot(SLOT_MODULE);
        return m.getItem() instanceof DepthModuleItem mod ? mod.getTier() : 1;
    }

    private static int stageFor(int d) {
        for (int i = STAGE_DEPTH.length - 1; i >= 0; i--)
            if (d >= STAGE_DEPTH[i]) return i + 1;
        return 0;
    }

    public static int depthForStage(int stage) {
        return stage >= 1 && stage <= STAGE_DEPTH.length ? STAGE_DEPTH[stage - 1] : 0;
    }

    /** Coolant usage per tick at this stage; JEI shows it with the same number. */
    public static int coolantPerTick(int stage) {
        return stage >= 1 && stage <= STAGE_COOLANT.length ? STAGE_COOLANT[stage - 1] : STAGE_COOLANT[0];
    }

    /** Look at the structure on the next tick: a frame block asks when a block of the chamber changed. */
    @Override
    public void requestCheck() { checkTimer = CHECK_INTERVAL; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CryoCoreBlockEntity be) {
        be.tick(level, pos, state);
    }

    private void tick(Level level, BlockPos pos, BlockState state) {
        // the structure: on the first tick after loading (the ports must be known at once), then once a second or when
        // a frame asks; formed, the chamber is drawn piece by piece (its frames), else it shows its blocks again
        if (structure == null || ++checkTimer >= CHECK_INTERVAL) {
            checkTimer = 0;
            structure = LateMachines.CRYO_CHAMBER.validate(level, pos, state.getValue(CryoCoreBlock.FACING));
            boolean nowFormed = structure.formed();
            if (nowFormed && !formed)
                com.jykito.industrialcore.advancement.VoltexEventTrigger.award(level, pos, 16,
                        com.jykito.industrialcore.advancement.VoltexEventTrigger.CRYO_FORMED);
            if (nowFormed != formed) { formed = nowFormed; setChanged(); }
            state = LateMachines.CRYO_CHAMBER.syncFrame(level, pos, state, nowFormed);
        }

        // Inflow per tick, the heat ports emptied: keep their space free, otherwise the pipes stop pumping.
        heatInflow = formed ? takeHeat(level) : 0;

        // An unformed chamber loses depth at once: there is nothing to hold it.
        if (!formed) {
            if (depth > 0) { depth = Math.max(0, depth - DEPTH_FALL * 4); setChanged(); }
            progress = 0;
            requiredStage = 0;
            setRunning(level, pos, state, false);
            return;
        }
        pumpPorts(level);

        // Depth follows inflow but stops at the module cap: without permission the chamber does not go deeper
        // however much heat you pour in. That is exactly what cannot be bypassed by adding more boilers.
        int cap = depthForStage(allowedStage());
        if (heatInflow > depth)      depth = Math.min(cap, depth + DEPTH_RISE);
        else if (heatInflow < depth) depth = Math.max(0, depth - DEPTH_FALL);
        if (depth > cap) depth = cap;   // the module was removed while running

        int stage = getStage();
        if (stage == 3 && lastStage != 3)   // advancement "At the Very Bottom": only at the moment of transition, not every tick
            com.jykito.industrialcore.advancement.VoltexEventTrigger.award(level, pos, 16,
                    com.jykito.industrialcore.advancement.VoltexEventTrigger.CRYO_STAGE_3);
        lastStage = stage;
        CryoRecipe recipe = findRecipe(level, stage);
        requiredStage = recipe != null ? recipe.getRequiredStage() : 0;

        boolean working = false;
        if (recipe != null) {
            int coolantPerTick = STAGE_COOLANT[Math.max(0, recipe.getRequiredStage() - 1)];
            int energyPerTick  = recipe.getEnergyCostPerTick();

            this.maxProgress = Math.max(1, (int)(recipe.getProcessingTime() / rodSpeedFactor()));

            boolean deepEnough = stage >= recipe.getRequiredStage();
            boolean hasCoolant = coolantTank.getFluidAmount() >= coolantPerTick
                    && hotTank.getSpace() >= coolantPerTick;
            boolean hasEnergy  = energyStorage.getEnergyStored() >= energyPerTick;

            // If any single condition fails, the work just stops and progress stays where it is.
            // There is no penalty for a drop on purpose: explosions are already taken by the magnet quench, and a second
            // failure of the same kind would make all the mod's multiblocks alike.
            if (deepEnough && hasCoolant && hasEnergy) {
                energyStorage.consumeEnergy(energyPerTick);
                cycleCoolant(coolantPerTick);
                wearRods(level, stage);
                progress++;
                working = true;
                if (progress >= maxProgress) { craft(recipe); progress = 0; }
            }
        } else {
            progress = 0;
        }

        setRunning(level, pos, state, working);
        setChanged();
    }

    // ---- ports ----

    /** Empties the heat ports of the chamber, at most {@link #MAX_HEAT} in all, and returns what it took. */
    private int takeHeat(Level level) {
        int taken = 0;
        if (structure != null)
            for (BlockPos p : structure.heat()) {
                if (taken >= MAX_HEAT) break;
                if (level.getBlockEntity(p) instanceof HeatPortBlockEntity port) taken += port.take(MAX_HEAT - taken);
            }
        return taken;
    }

    /**
     * The exchange with the ports of a formed chamber, once a tick: energy into the core's buffer, items and coolant from
     * the input ports, the result and both out tanks into the output ports.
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
            port.linkCore(worldPosition);   // the pattern port is labelled in the AE2 terminal with this chamber's name
            if (port.acceptsItems()) pullItems(port);
            if (port.acceptsFluids()) pullCoolant(port);
        }
        for (BlockPos p : structure.outputs()) {
            if (!(level.getBlockEntity(p) instanceof ItemFluidPortBlockEntity port)) continue;
            port.linkCore(worldPosition);
            if (port.acceptsItems()) pushOutput(port);
            if (port.acceptsFluids()) {
                // the product first, then the spent coolant, as the chamber always gave them out
                pushFluid(productTank, port);
                pushFluid(hotTank, port);
            }
        }
    }

    /** Items of an input port into the chamber's slots, each by the slot rules: input, rods, depth module. */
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

    /** Coolant from the tanks of an input port into the coolant tank (it takes nothing else). */
    private void pullCoolant(ItemFluidPortBlockEntity port) {
        for (FluidTank tank : port.tanks()) {
            if (tank.isEmpty() || !coolantTank.isFluidValid(tank.getFluid())) continue;
            int room = coolantTank.fill(tank.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
            if (room <= 0) return;
            coolantTank.fill(tank.drain(room, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** The output slot into an output port, as much as fits. */
    private void pushOutput(ItemFluidPortBlockEntity port) {
        ItemStack out = itemHandler.getStackInSlot(SLOT_OUTPUT);
        if (out.isEmpty()) return;
        int moved = out.getCount() - port.insertOutput(out.copy(), true).getCount();
        if (moved > 0) port.insertOutput(itemHandler.extractItem(SLOT_OUTPUT, moved, false), false);
    }

    /** A tank of the chamber into an output port, as much as fits (the port picks its own tank for the fluid). */
    private static void pushFluid(FluidTank tank, ItemFluidPortBlockEntity port) {
        if (tank.isEmpty()) return;
        int room = port.getFluids().fill(tank.getFluid().copy(), IFluidHandler.FluidAction.SIMULATE);
        if (room > 0) port.getFluids().fill(tank.drain(room, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
    }

    // ---- work ----

    /** Coolant passes through the chamber and leaves hot; the enricher refreshes it. */
    private void cycleCoolant(int amount) {
        coolantTank.drain(amount, IFluidHandler.FluidAction.EXECUTE);
        hotTank.fill(new FluidStack(ModFluids.SOURCE_HOT_COOLANT.get(), amount), IFluidHandler.FluidAction.EXECUTE);
    }

    /** Rods are heat exchangers inside: they speed up the work and wear out faster the deeper the chamber is. */
    private float rodSpeedFactor() {
        float f = 1f;
        for (int s = SLOT_ROD_FIRST; s <= SLOT_ROD_LAST; s++)
            f += rodBonus(itemHandler.getStackInSlot(s));
        return f;
    }

    private void wearRods(Level level, int stage) {
        rodWear += Math.max(1, stage * stage); // the third stage wears them nine times faster than the first
        if (rodWear < WEAR_PER_POINT) return;
        rodWear -= WEAR_PER_POINT;

        // ALL inserted rods wear at once: three rods give four times the speed, but also
        // wear out three times faster. Otherwise filling every slot would be a free win.
        for (int s = SLOT_ROD_FIRST; s <= SLOT_ROD_LAST; s++) {
            ItemStack rod = itemHandler.getStackInSlot(s);
            if (rod.isEmpty()) continue;
            if (rod.hurt(1, level.random, null)) itemHandler.setStackInSlot(s, ItemStack.EMPTY);
        }
    }

    /**
     * LIT while the chamber works (with the shared grace against flicker). The towers' light comes from it: the core's
     * renderer lights each tower's slots while LIT and the stage has reached that tower.
     */
    private void setRunning(Level level, BlockPos pos, BlockState state, boolean running) {
        MachineLit.tick(this, level, pos, state, CryoCoreBlock.LIT, running);
    }

    @Nullable
    private CryoRecipe findRecipe(Level level, int stage) {
        return recipeCache.get(() -> {
            ItemStack in = itemHandler.getStackInSlot(SLOT_INPUT);
            if (in.isEmpty()) return null;
            for (CryoRecipe r : level.getRecipeManager().getAllRecipesFor(ModRecipes.CRYO_FREEZING_TYPE.get())) {
                if (!r.inputMatches(in)) continue;
                if (r.hasItemResult() && !fitsOutput(r.getResult())) continue;
                if (r.hasFluidResult()) {
                    FluidStack out = r.makeFluidResult();
                    if (!productTank.isEmpty() && !productTank.getFluid().isFluidEqual(out)) continue;
                    if (productTank.getSpace() < out.getAmount()) continue;
                }
                return r;
            }
            return null;
        });
    }

    private boolean fitsOutput(ItemStack result) {
        ItemStack out = itemHandler.getStackInSlot(SLOT_OUTPUT);
        if (out.isEmpty()) return true;
        if (!ItemStack.isSameItemSameTags(out, result)) return false;
        return out.getCount() + result.getCount() <= out.getMaxStackSize();
    }

    private void craft(CryoRecipe recipe) {
        itemHandler.extractItem(SLOT_INPUT, recipe.getIngredientCount(), false);
        if (recipe.hasItemResult())
            itemHandler.insertItem(SLOT_OUTPUT, recipe.getResult().copy(), false);
        if (recipe.hasFluidResult())
            productTank.fill(recipe.makeFluidResult(), IFluidHandler.FluidAction.EXECUTE);
    }

    /** The core is being broken: the chamber's frames turn back into its blocks and the hidden ports show again. */
    public void dismantle(Level level) {
        LateMachines.CRYO_CHAMBER.syncFrame(level, worldPosition, getBlockState(), false);
    }

    /** Broken core: rods, depth module, input and output fall out; the tanks are lost, as with the other machines. */
    public void dropContents() {
        if (level == null || level.isClientSide()) return;
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack s = itemHandler.getStackInSlot(i);
            if (!s.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), s);
        }
    }

    // Panel frosting by stage was removed. Tinting was tried and did not and will not work:
    // tint MULTIPLIES the colour, so it can only darken, and frost has to make the glass whiter.
    // If we come back to it, only as a layer over the panel with a separate frost texture.

    /**
     * What keeps the chamber from forming, as a chat line, or null if it is formed: the first block out of place
     * ("Missing: <block> @ x, y, z"), else the kind of port it still lacks. A fresh check, not the last one of the tick.
     */
    @Nullable
    public MutableComponent firstMismatch(Level level, BlockPos pos, BlockState state) {
        LateMultiblockPattern.Result r = LateMachines.CRYO_CHAMBER.validate(level, pos, state.getValue(CryoCoreBlock.FACING));
        BlockPos at = r.at();
        return switch (r.problem()) {
            case NONE -> null;
            case WRONG_BLOCK -> Component.translatable("msg.industrial_core.cryo.missing", Component.empty()
                    .append(r.expected() == LateMultiblockPattern.Cell.FIXED ? ModBlocks.REFRIGERATION_CHAMBER.get().getName()
                            : ModBlocks.CRYO_CASING.get().getName())
                    .append(" @ " + at.getX() + ", " + at.getY() + ", " + at.getZ()));
            case NO_INPUT -> Component.translatable("gui.industrial_core.late_core.no_input");
            case NO_OUTPUT -> Component.translatable("gui.industrial_core.late_core.no_output");
            case NO_ENERGY -> Component.translatable("gui.industrial_core.late_core.no_energy");
            case NO_HEAT -> Component.translatable("gui.industrial_core.late_core.no_heat");
            case CHEMICAL_PORT -> Component.translatable("gui.industrial_core.late_core.chemical_port", at.getX(), at.getY(), at.getZ());
            case DUPLICATE_UPGRADE -> Component.translatable("gui.industrial_core.late_core.duplicate_upgrade", at.getX(), at.getY(), at.getZ());
        };
    }

    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public Component getDisplayName() { return Component.translatable("block.industrial_core.cryo_core"); }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new CryoChamberMenu(id, inv, this, this.data);
    }

    /**
     * The formed chamber is drawn around its core ({@code client.LateFramedRenderer}), so the render box takes the whole
     * chamber: the back row 4 blocks behind the core, the sides 3 either way, the plinth 1 below, the towers' caps 3
     * layers above (5 sideways, 4 up and down, the same for every facing). Forge 1.20.1 asks the block entity for this
     * box, NeoForge 1.21.1 asks the renderer.
     */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(5, 4, 5);
    }

    @Override
    public void onLoad() {
        super.onLoad();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("inventory", itemHandler.serializeNBT());
        tag.putInt("energy", energyStorage.getEnergyStored());
        tag.put("coolantTank", coolantTank.writeToNBT(new CompoundTag()));
        tag.put("hotTank",     hotTank.writeToNBT(new CompoundTag()));
        tag.put("productTank", productTank.writeToNBT(new CompoundTag()));
        tag.putBoolean("formed", formed);
        tag.putInt("depth", depth);
        tag.putInt("progress", progress);
        tag.putInt("rodWear", rodWear);
        tag.putInt("heatInflow", heatInflow);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // ⚠️ deserializeNBT takes the slot count from NBT, not from the code. Chambers saved before
        // the module slot existed bring Size=5 and shrink the storage back; the tick then
        // crashes on the sixth slot. We drop Size, so the size stays as in the code and the items
        // go to their own indices. The same trap waits for any machine whose
        // slot list grew.
        CompoundTag inv = tag.getCompound("inventory").copy();
        inv.remove("Size");
        itemHandler.deserializeNBT(inv);
        energyStorage.setEnergy(tag.getInt("energy"));
        coolantTank.readFromNBT(tag.getCompound("coolantTank"));
        hotTank.readFromNBT(tag.getCompound("hotTank"));
        productTank.readFromNBT(tag.getCompound("productTank"));
        formed = tag.getBoolean("formed");
        depth = tag.getInt("depth");
        progress = tag.getInt("progress");
        rodWear = tag.getInt("rodWear");
        heatInflow = tag.getInt("heatInflow");
    }
}
