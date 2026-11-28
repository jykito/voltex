package com.jykito.industrialcore.module;

/**
 * The drill modules. They replace vanilla enchanting on the drills: each drill has four typed slots (fortune or silk
 * touch, efficiency, energy saving, filter), and the levels of the installed modules become the drill's enchantments.
 */
public enum DrillModule {
    FORTUNE("fortune", 0, 3, 0x5CD6F0),
    SILK_TOUCH("silk_touch", 0, 1, 0xF0E0F0),
    EFFICIENCY("efficiency", 1, 5, 0xFFD03A),
    ENERGY_SAVING("energy_saving", 2, 3, 0x6ED64A),
    FILTER("filter", 3, 1, 0xC8C8D0);

    /** Drill slots, in the order the table shows them. */
    public static final int SLOTS = 4;
    /** Cells in the filter list. */
    public static final int FILTER_CELLS = 9;
    /** Energy saving per level, in percent of the energy per block. */
    public static final int ENERGY_SAVING_PER_LEVEL = 15;
    /** With Efficiency V the industrial drill breaks instantly what is no harder than this (cobblestone 2.0; stone 1.5, deepslate 3.0). */
    public static final float INSTANT_HARDNESS = 2.0f;

    public final String id;
    /** The drill slot this module goes into. */
    public final int slot;
    public final int maxLevel;
    public final int tint;

    DrillModule(String id, int slot, int maxLevel, int tint) {
        this.id = id;
        this.slot = slot;
        this.maxLevel = maxLevel;
        this.tint = tint;
    }

    /** Registry id of the module item of this level. */
    public String itemId(int level) {
        return maxLevel > 1 ? "drill_module_" + id + "_" + level : "drill_module_" + id;
    }
}
