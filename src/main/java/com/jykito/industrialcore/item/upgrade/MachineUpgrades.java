package com.jykito.industrialcore.item.upgrade;

import com.jykito.industrialcore.api.AddonUpgrade;
import com.jykito.industrialcore.api.UpgradeEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the upgrades in the machine slots give. A snapshot for one tick.
 * <p>
 * The rules are the same for all machines: accelerators multiply per item in the stack, of the
 * parallel modules the strongest one is taken, a directional upgrade sets the side for its mode
 * (with two of the same kind the lower slot wins). A machine reads only what it can use and ignores
 * the rest, for example the furnace does not look at fluid sides.
 * <p>
 * {@code fluidPulls} lists every fluid pull side, in slot order, for a machine that takes two fluids
 * from two places (the stone generator: water from one side, lava from another).
 * <p>
 * Upgrades of add-ons ({@link AddonUpgrade}, API 5) add their speed, energy and parallels to the same numbers; what
 * else they give is in {@code addons}: fluids kept endless ({@link #keepFull}), values of the add-on's own
 * ({@link #value}) and the stacks whose own tick the machine runs ({@link #tickAddons}).
 */
public record MachineUpgrades(float timeMultiplier, float energyMultiplier, int parallel,
                              @Nullable Direction itemPush, @Nullable Direction itemPull,
                              @Nullable Direction fluidPush, @Nullable Direction fluidPull, List<Direction> fluidPulls,
                              Addons addons) {

    /** What the add-on upgrades in the slots give besides speed, energy and parallels (API 5). */
    public record Addons(Set<Fluid> endless, Map<ResourceLocation, Float> values, List<ItemStack> stacks) {
        public static final Addons NONE = new Addons(Set.of(), Map.of(), List.of());
    }

    /** The snapshot without add-on upgrades, as before API 5. */
    public MachineUpgrades(float timeMultiplier, float energyMultiplier, int parallel,
                           @Nullable Direction itemPush, @Nullable Direction itemPull,
                           @Nullable Direction fluidPush, @Nullable Direction fluidPull, List<Direction> fluidPulls) {
        this(timeMultiplier, energyMultiplier, parallel, itemPush, itemPull, fluidPush, fluidPull, fluidPulls, Addons.NONE);
    }

    /** Upgrade slots {@code first..last} inclusive. */
    public static MachineUpgrades scan(IItemHandler handler, int first, int last) {
        float time = 1.0f, energy = 1.0f;
        int parallel = 1;
        Direction itemPush = null, itemPull = null, fluidPush = null, fluidPull = null;
        List<Direction> fluidPulls = new ArrayList<>(2);
        UpgradeEffects effects = null;
        List<ItemStack> addonStacks = null;
        for (int s = first; s <= last; s++) {
            ItemStack stack = handler.getStackInSlot(s);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof AcceleratorItem acc) {
                for (int c = 0; c < stack.getCount(); c++) {
                    time   *= acc.getSpeedMultiplier();
                    energy *= acc.getEnergyMultiplier();
                }
            } else if (stack.getItem() instanceof ParallelModuleItem pm) {
                parallel = Math.max(parallel, pm.getParallelCount());
            } else if (stack.getItem() instanceof AdvancedParallelModuleItem adv) {
                parallel = Math.max(parallel, adv.getParallelCount());
            } else if (stack.getItem() instanceof AddonUpgrade addon) {
                if (effects == null) {
                    effects = new UpgradeEffects();
                    addonStacks = new ArrayList<>(2);
                }
                addon.apply(stack, effects);
                addonStacks.add(stack);
            } else if (stack.getItem() instanceof DirectionalUpgradeItem dir) {
                Direction d = DirectionalUpgradeItem.getStoredDirection(stack);
                if (d != null) switch (dir.getMode()) {
                    case ITEM_PUSH  -> itemPush  = d;
                    case ITEM_PULL  -> itemPull  = d;
                    case FLUID_PUSH -> fluidPush = d;
                    case FLUID_PULL -> {
                        fluidPull = d;
                        if (!fluidPulls.contains(d)) fluidPulls.add(d);
                    }
                }
            }
        }
        if (effects == null)
            return new MachineUpgrades(time, energy, parallel, itemPush, itemPull, fluidPush, fluidPull, fluidPulls);
        return new MachineUpgrades(time * effects.time(), energy * effects.energy(), Math.max(parallel, effects.parallel()),
                itemPush, itemPull, fluidPush, fluidPull, fluidPulls,
                new Addons(Set.copyOf(effects.endless()), Map.copyOf(effects.values()), List.copyOf(addonStacks)));
    }

    /** Whether an add-on upgrade in the slots made this fluid endless. */
    public boolean endless(Fluid fluid) {
        return addons.endless().contains(fluid);
    }

    /** A value of an add-on's own, summed over its upgrades in the slots; 0 without one. */
    public float value(ResourceLocation id) {
        return addons.values().getOrDefault(id, 0f);
    }

    /**
     * Fills an input tank to the brim with a fluid an add-on upgrade made endless: the tank holds it, or is empty and
     * takes it. Call it on the server tick after the scan, only on tanks that pipes cannot drain. True if it filled.
     */
    public boolean keepFull(FluidTank tank) {
        if (addons.endless().isEmpty()) return false;
        for (Fluid fluid : addons.endless()) {
            FluidStack held = tank.getFluid();
            if (held.isEmpty() ? !tank.isFluidValid(new FluidStack(fluid, 1)) : held.getFluid() != fluid) continue;
            int room = tank.getCapacity() - held.getAmount();
            return room > 0 && tank.fill(new FluidStack(fluid, room), IFluidHandler.FluidAction.EXECUTE) > 0;
        }
        return false;
    }

    /** Runs the own tick of every add-on upgrade in the slots ({@link AddonUpgrade#tick}); on the server only. */
    public void tickAddons(Level level, BlockPos pos, BlockEntity machine) {
        if (addons.stacks().isEmpty() || !(level instanceof ServerLevel server)) return;
        for (ItemStack stack : addons.stacks())
            if (stack.getItem() instanceof AddonUpgrade addon) addon.tick(stack, server, pos, machine);
    }

    /** Cycle time with accelerators, at least 1 tick. */
    public int scaleTime(int baseTicks) {
        return Math.max(1, (int) (baseTicks * timeMultiplier));
    }

    /** Usage per tick with accelerators, at least 1 FE. */
    public int scaleEnergy(int baseFe) {
        return Math.max(1, (int) (baseFe * energyMultiplier));
    }
}
