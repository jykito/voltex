package com.jykito.industrialcore.api;

/**
 * The energy a multiblock core draws from an energy port (API 3). The cores of Voltex take energy from the block entity of
 * any port of role {@code ENERGY} that implements this, not only from Voltex's own energy connector
 * ({@code EnergyPortBlockEntity} implements it too).
 * <p>
 * An add-on energy port (one fed by another mod's power network, say) extends {@code MultiblockPortBlock} with
 * {@code Kind.ENERGY}, returns its own block entity from {@code newBlockEntity} (and its own ticker, if it ticks), and that
 * block entity implements this interface. How the port gets its energy is its own business; the core only draws from it.
 */
public interface MultiblockEnergyPort {

    /** FE in the port now. */
    int energyStored();

    /**
     * How much the port holds at most. The core window shows the sum over the ports, and a step of a batch that costs more
     * than the sum is paid over several ticks.
     */
    int energyCapacity();

    /** Takes up to {@code max} FE out of the port and returns how much it took; marks the port changed when it took any. */
    int drawEnergy(int max);
}
