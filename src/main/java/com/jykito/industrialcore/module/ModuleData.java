package com.jykito.industrialcore.module;

import com.jykito.industrialcore.item.ModDataComponents;
import com.jykito.industrialcore.item.custom.EnergyDrillItem;
import com.jykito.industrialcore.item.custom.NexiteArmorItem;
import com.jykito.industrialcore.item.custom.PlasmaArmorItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Modules installed in an item (a Nexite or Plasma armor piece, or a drill) and the settings kept on each module.
 * <p>
 * The host keeps its modules in the MODULES component, each with its slot. A module's own setting (on/off, slider
 * value, jetpack mode, filter list) lives in the module stack's components, so it travels with the board. Component
 * values are immutable: every read hands out a copy and every write builds a new list.
 */
public final class ModuleData {
    private ModuleData() {}

    // ── hosts ──

    public static boolean isSuitPiece(ItemStack s) {
        return s.getItem() instanceof NexiteArmorItem || s.getItem() instanceof PlasmaArmorItem;
    }

    public static boolean isNexite(ItemStack s) { return s.getItem() instanceof NexiteArmorItem; }

    public static boolean isDrill(ItemStack s) { return s.getItem() instanceof EnergyDrillItem; }

    public static boolean isHost(ItemStack s) { return isSuitPiece(s) || isDrill(s); }

    /** The armor slot of a suit piece, or null for anything else. */
    public static EquipmentSlot piece(ItemStack s) {
        return isSuitPiece(s) ? ((ArmorItem) s.getItem()).getEquipmentSlot() : null;
    }

    /** How many module slots the item has: one per module its piece can take, four on a drill. */
    public static int slotCount(ItemStack host) {
        if (isDrill(host)) return DrillModule.SLOTS;
        EquipmentSlot p = piece(host);
        if (p == null) return 0;
        int n = 0;
        for (ArmorModule m : ArmorModule.values())
            if (m.piece == p && (!m.nexiteOnly || isNexite(host))) n++;
        return n;
    }

    // ── the module list ──

    private static List<ModuleList.Entry> list(ItemStack host) {
        return host.getOrDefault(ModDataComponents.MODULES.get(), ModuleList.EMPTY).entries();
    }

    /** The stored stack in a slot (not a copy: read only), or null. */
    private static ItemStack entry(ItemStack host, int slot) {
        for (ModuleList.Entry e : list(host)) if (e.slot() == slot) return e.item();
        return null;
    }

    public static boolean hasAny(ItemStack host) { return !list(host).isEmpty(); }

    public static ItemStack get(ItemStack host, int slot) {
        ItemStack e = entry(host, slot);
        return e == null ? ItemStack.EMPTY : e.copy();
    }

    public static void set(ItemStack host, int slot, ItemStack module) {
        List<ModuleList.Entry> l = new ArrayList<>();
        for (ModuleList.Entry e : list(host)) if (e.slot() != slot) l.add(e);
        if (!module.isEmpty()) l.add(new ModuleList.Entry(slot, module.copyWithCount(1)));
        if (l.isEmpty()) host.remove(ModDataComponents.MODULES.get());
        else host.set(ModDataComponents.MODULES.get(), new ModuleList(List.copyOf(l)));
    }

    /** The stored stack of an installed armor module (read only), or null. */
    private static ItemStack find(ItemStack host, ArmorModule type) {
        for (ModuleList.Entry e : list(host))
            if (e.item().getItem() instanceof ArmorModuleItem a && a.type == type) return e.item();
        return null;
    }

    /** The slot holding this armor module, or -1. */
    public static int findSlot(ItemStack host, ArmorModule type) {
        for (ModuleList.Entry e : list(host))
            if (e.item().getItem() instanceof ArmorModuleItem a && a.type == type) return e.slot();
        return -1;
    }

    public static boolean has(ItemStack host, ArmorModule type) { return find(host, type) != null; }

    /** Installed and, for a toggle, switched on. */
    public static boolean active(ItemStack host, ArmorModule type) {
        ItemStack m = find(host, type);
        return m != null && !(type.control == ArmorModule.Control.TOGGLE && !isOn(m));
    }

    /** The slider value or jetpack mode of an installed module, its default when never set, -1 when not installed. */
    public static int value(ItemStack host, ArmorModule type) {
        ItemStack m = find(host, type);
        return m == null ? -1 : value(m);
    }

    /** The level of an installed drill module kind, 0 when none. */
    public static int level(ItemStack host, DrillModule kind) {
        ItemStack e = entry(host, kind.slot);
        return e != null && e.getItem() instanceof DrillModuleItem d && d.kind == kind ? d.level : 0;
    }

    /** May this module go into this slot of this host? One of each armor module; drill modules by their typed slot. */
    public static boolean accepts(ItemStack host, int slot, ItemStack module) {
        if (slot < 0 || slot >= slotCount(host)) return false;
        if (module.getItem() instanceof ArmorModuleItem a) {
            if (piece(host) != a.type.piece || (a.type.nexiteOnly && !isNexite(host))) return false;
            int at = findSlot(host, a.type);
            return at < 0 || at == slot;
        }
        if (module.getItem() instanceof DrillModuleItem d) return isDrill(host) && d.kind.slot == slot;
        return false;
    }

    // ── settings on a module stack ──

    public static boolean isOn(ItemStack module) {
        return !module.getOrDefault(ModDataComponents.MODULE_OFF.get(), false);
    }

    public static void setOn(ItemStack module, boolean on) {
        if (on) module.remove(ModDataComponents.MODULE_OFF.get());
        else module.set(ModDataComponents.MODULE_OFF.get(), true);
    }

    public static int value(ItemStack module) {
        if (!(module.getItem() instanceof ArmorModuleItem a)) return 0;
        Integer v = module.get(ModDataComponents.MODULE_VALUE.get());
        return v == null ? a.type.def : a.type.clamp(v);
    }

    public static void setValue(ItemStack module, int v) {
        if (module.getItem() instanceof ArmorModuleItem a) module.set(ModDataComponents.MODULE_VALUE.get(), a.type.clamp(v));
    }

    private static List<ModuleList.Entry> filter(ItemStack module) {
        return module.getOrDefault(ModDataComponents.MODULE_FILTER.get(), ModuleList.EMPTY).entries();
    }

    public static ItemStack filterCell(ItemStack module, int i) {
        for (ModuleList.Entry e : filter(module)) if (e.slot() == i) return e.item().copy();
        return ItemStack.EMPTY;
    }

    public static void setFilterCell(ItemStack module, int i, ItemStack ghost) {
        List<ModuleList.Entry> l = new ArrayList<>();
        for (ModuleList.Entry e : filter(module)) if (e.slot() != i) l.add(e);
        if (!ghost.isEmpty()) l.add(new ModuleList.Entry(i, ghost.copyWithCount(1)));
        if (l.isEmpty()) module.remove(ModDataComponents.MODULE_FILTER.get());
        else module.set(ModDataComponents.MODULE_FILTER.get(), new ModuleList(List.copyOf(l)));
    }

    public static int filterCount(ItemStack module) { return filter(module).size(); }

    /** Is this drop on the drill's filter list (same item)? */
    public static boolean filtered(ItemStack drill, ItemStack drop) {
        ItemStack f = entry(drill, DrillModule.FILTER.slot);
        if (f == null || drop.isEmpty()) return false;
        for (ModuleList.Entry e : filter(f)) if (e.item().is(drop.getItem())) return true;
        return false;
    }
}
