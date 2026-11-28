package com.jykito.industrialcore.module;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * The power suit modules (Nexite and Plasma). Each one fits one armor piece; the jetpack only fits the Nexite chestplate
 * (Plasma's full set already flies). A module is installed at the assembly table, its setting lives on the module stack
 * (see {@link ModuleData}) and is changed in the table window or the panel opened with Shift+RMB / the suit key.
 */
public enum ArmorModule {
    NIGHT_VISION("night_vision", EquipmentSlot.HEAD, false, Control.TOGGLE, 0x9EF04C, 0, 0, 0, 0),
    FEEDING("feeding", EquipmentSlot.HEAD, false, Control.TOGGLE, 0xFF8A3A, 0, 0, 0, 0),
    BATTERY("battery", EquipmentSlot.CHEST, false, Control.NONE, 0x4ED6B0, 0, 0, 0, 0),
    JETPACK("jetpack", EquipmentSlot.CHEST, true, Control.SWITCH, 0xFF9A2A, 0, 2, 1, 1),
    FLIGHT_SPEED("flight_speed", EquipmentSlot.CHEST, false, Control.SLIDER, 0x8FC8FF, 50, 250, 100, 10),
    VERTICAL_FLIGHT("vertical_flight", EquipmentSlot.CHEST, false, Control.SLIDER, 0x52B8FF, 100, 300, 100, 10),
    AIR_MINING("air_mining", EquipmentSlot.CHEST, false, Control.TOGGLE, 0xD09858, 0, 0, 0, 0),
    RUN_SPEED("run_speed", EquipmentSlot.LEGS, false, Control.SLIDER, 0xFFCF3A, 0, 60, 30, 5),
    /** Jump height in tenths of a block. */
    JUMP("jump", EquipmentSlot.FEET, false, Control.SLIDER, 0xFF62CF, 10, 30, 20, 1);

    /** How the module is set in the window: nothing, on/off, a slider or the jetpack's three positions. */
    public enum Control { NONE, TOGGLE, SLIDER, SWITCH }

    public final String id;
    public final EquipmentSlot piece;
    public final boolean nexiteOnly;
    public final Control control;
    /** The module's colour in the window (slider and toggle fill). */
    public final int tint;
    /** Slider or switch range, default and step (unused for toggles). */
    public final int min, max, def, step;

    ArmorModule(String id, EquipmentSlot piece, boolean nexiteOnly, Control control, int tint, int min, int max, int def, int step) {
        this.id = id;
        this.piece = piece;
        this.nexiteOnly = nexiteOnly;
        this.control = control;
        this.tint = tint;
        this.min = min;
        this.max = max;
        this.def = def;
        this.step = step;
    }

    /** Registry id of the module item. */
    public String itemId() { return "armor_module_" + id; }

    /** Lang key of the module's short name in the window rows. */
    public String nameKey() { return "gui.industrial_core.armor_module." + id; }

    public int clamp(int v) {
        int c = Math.max(min, Math.min(max, v));
        return step > 1 ? min + Math.round((c - min) / (float) step) * step : c;
    }

    // ── energy, FE ──
    public static final int NIGHT_VISION_FE_PER_SECOND = 40;    // 2 FE/t
    public static final int FEEDING_FE_PER_ITEM = 1000;
    public static final int JETPACK_THRUST_FE_PER_TICK = 25;
    public static final int JETPACK_HOVER_FE_PER_TICK = 5;
    public static final int FLIGHT_SPEED_MAX_FE_PER_TICK = 5;   // at 250 %, scales down to 0 at 100 %
    public static final int RUN_SPEED_MAX_FE_PER_TICK = 3;      // at +60 %, only while moving
    public static final int JUMP_FE = 50;
    /** Feeding starts when the hunger bar is down by this many points (3 shanks). */
    public static final int FEEDING_HUNGER_GAP = 6;
}
