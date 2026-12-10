package com.jykito.industrialcore.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the add-on upgrades in a machine's slots give (API 5): {@link AddonUpgrade#apply} writes into it while
 * {@code MachineUpgrades.scan} takes the snapshot. Made by the scan, one for the whole set of slots.
 */
public final class UpgradeEffects {
    private float time = 1.0f, energy = 1.0f;
    private int parallel = 1;
    private final Set<Fluid> endless = new LinkedHashSet<>();
    private final Map<ResourceLocation, Float> values = new HashMap<>();

    /** Multiplies the cycle time, as Voltex's accelerator does (below 1 is faster). */
    public UpgradeEffects multiplyTime(float factor) {
        time *= factor;
        return this;
    }

    /** Multiplies the energy a tick, as Voltex's accelerator does. */
    public UpgradeEffects multiplyEnergy(float factor) {
        energy *= factor;
        return this;
    }

    /** Runs at least this many recipes at once; of the parallels in the slots, Voltex's included, the most is taken. */
    public UpgradeEffects parallel(int count) {
        parallel = Math.max(parallel, count);
        return this;
    }

    /** Input tanks of the machine that take this fluid are kept full of it (see {@code MachineUpgrades.keepFull}). */
    public UpgradeEffects endlessFluid(Fluid fluid) {
        endless.add(fluid);
        return this;
    }

    /**
     * Adds to a value of the add-on's own, summed over the stacks, for machines that read it with
     * {@code MachineUpgrades.value(id)}. Voltex's own machines read none.
     */
    public UpgradeEffects add(ResourceLocation id, float amount) {
        values.merge(id, amount, Float::sum);
        return this;
    }

    public float time() {
        return time;
    }

    public float energy() {
        return energy;
    }

    public int parallel() {
        return parallel;
    }

    public Set<Fluid> endless() {
        return endless;
    }

    public Map<ResourceLocation, Float> values() {
        return values;
    }
}
