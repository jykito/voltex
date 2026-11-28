package com.jykito.industrialcore.module;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.item.custom.EnergyDrillItem;
import com.jykito.industrialcore.item.custom.NexiteArmorItem;
import com.jykito.industrialcore.item.custom.PlasmaArmorItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * Modules installed in an item (a Nexite or Plasma armor piece, or a drill) and the settings kept on each module.
 * <p>
 * The host keeps its modules as a list of saved stacks under {@link #TAG}, each with its slot. A module's own setting
 * (on/off, slider value, jetpack mode, filter list) lives in the module stack's tag, so it travels with the board.
 * Reads that run every tick look at the saved compounds directly and do not build stacks.
 */
public final class ModuleData {
    private ModuleData() {}

    public static final String TAG = "VoltexModules";
    private static final String SLOT = "Slot", ITEM = "Item", OFF = "Off", VALUE = "Value", FILTER = "Filter";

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

    private static ListTag list(ItemStack host) {
        CompoundTag t = host.getTag();
        return t != null && t.contains(TAG, Tag.TAG_LIST) ? t.getList(TAG, Tag.TAG_COMPOUND) : new ListTag();
    }

    /** The saved stack compound of the module in a slot, or null. */
    private static CompoundTag entry(ItemStack host, int slot) {
        ListTag l = list(host);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            if (e.getByte(SLOT) == slot) return e.getCompound(ITEM);
        }
        return null;
    }

    public static boolean hasAny(ItemStack host) { return !list(host).isEmpty(); }

    public static ItemStack get(ItemStack host, int slot) {
        CompoundTag e = entry(host, slot);
        return e == null ? ItemStack.EMPTY : ItemStack.of(e);
    }

    public static void set(ItemStack host, int slot, ItemStack module) {
        ListTag old = list(host), l = new ListTag();
        for (int i = 0; i < old.size(); i++)
            if (old.getCompound(i).getByte(SLOT) != slot) l.add(old.getCompound(i));
        if (!module.isEmpty()) {
            CompoundTag e = new CompoundTag();
            e.putByte(SLOT, (byte) slot);
            e.put(ITEM, module.copyWithCount(1).save(new CompoundTag()));
            l.add(e);
        }
        if (l.isEmpty()) {
            CompoundTag t = host.getTag();
            if (t != null) { t.remove(TAG); if (t.isEmpty()) host.setTag(null); }
        } else {
            host.getOrCreateTag().put(TAG, l);
        }
    }

    private static String idOf(CompoundTag stackTag) { return stackTag.getString("id"); }

    private static String fullId(String path) { return IndustrialCore.MODID + ":" + path; }

    /** The slot holding this armor module, or -1. */
    public static int findSlot(ItemStack host, ArmorModule type) {
        String want = fullId(type.itemId());
        ListTag l = list(host);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            if (want.equals(idOf(e.getCompound(ITEM)))) return e.getByte(SLOT);
        }
        return -1;
    }

    /** The settings tag of an installed armor module (may be empty), or null when it is not installed. */
    private static CompoundTag settings(ItemStack host, ArmorModule type) {
        String want = fullId(type.itemId());
        ListTag l = list(host);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag item = l.getCompound(i).getCompound(ITEM);
            if (want.equals(idOf(item))) return item.getCompound("tag");
        }
        return null;
    }

    public static boolean has(ItemStack host, ArmorModule type) { return settings(host, type) != null; }

    /** Installed and, for a toggle, switched on. */
    public static boolean active(ItemStack host, ArmorModule type) {
        CompoundTag s = settings(host, type);
        return s != null && !(type.control == ArmorModule.Control.TOGGLE && s.getBoolean(OFF));
    }

    /** The slider value or jetpack mode of an installed module, its default when never set, -1 when not installed. */
    public static int value(ItemStack host, ArmorModule type) {
        CompoundTag s = settings(host, type);
        if (s == null) return -1;
        return s.contains(VALUE) ? type.clamp(s.getInt(VALUE)) : type.def;
    }

    /** The level of an installed drill module kind, 0 when none. */
    public static int level(ItemStack host, DrillModule kind) {
        CompoundTag e = entry(host, kind.slot);
        if (e == null) return 0;
        if (net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(idOf(e)))
                instanceof DrillModuleItem d && d.kind == kind) return d.level;
        return 0;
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
        return !(module.hasTag() && module.getTag().getBoolean(OFF));
    }

    public static void setOn(ItemStack module, boolean on) {
        if (on) { if (module.hasTag()) module.getTag().remove(OFF); }
        else module.getOrCreateTag().putBoolean(OFF, true);
    }

    public static int value(ItemStack module) {
        if (!(module.getItem() instanceof ArmorModuleItem a)) return 0;
        return module.hasTag() && module.getTag().contains(VALUE) ? a.type.clamp(module.getTag().getInt(VALUE)) : a.type.def;
    }

    public static void setValue(ItemStack module, int v) {
        if (module.getItem() instanceof ArmorModuleItem a) module.getOrCreateTag().putInt(VALUE, a.type.clamp(v));
    }

    public static ItemStack filterCell(ItemStack module, int i) {
        if (!module.hasTag() || !module.getTag().contains(FILTER, Tag.TAG_LIST)) return ItemStack.EMPTY;
        ListTag l = module.getTag().getList(FILTER, Tag.TAG_COMPOUND);
        for (int k = 0; k < l.size(); k++)
            if (l.getCompound(k).getByte(SLOT) == i) return ItemStack.of(l.getCompound(k));
        return ItemStack.EMPTY;
    }

    public static void setFilterCell(ItemStack module, int i, ItemStack ghost) {
        ListTag old = module.hasTag() ? module.getTag().getList(FILTER, Tag.TAG_COMPOUND) : new ListTag(), l = new ListTag();
        for (int k = 0; k < old.size(); k++)
            if (old.getCompound(k).getByte(SLOT) != i) l.add(old.getCompound(k));
        if (!ghost.isEmpty()) {
            CompoundTag e = ghost.copyWithCount(1).save(new CompoundTag());
            e.putByte(SLOT, (byte) i);
            l.add(e);
        }
        if (l.isEmpty()) { if (module.hasTag()) module.getTag().remove(FILTER); }
        else module.getOrCreateTag().put(FILTER, l);
    }

    public static int filterCount(ItemStack module) {
        return module.hasTag() ? module.getTag().getList(FILTER, Tag.TAG_COMPOUND).size() : 0;
    }

    /** Is this drop on the drill's filter list (same item)? */
    public static boolean filtered(ItemStack drill, ItemStack drop) {
        CompoundTag e = entry(drill, DrillModule.FILTER.slot);
        if (e == null || drop.isEmpty()) return false;
        ListTag l = e.getCompound("tag").getList(FILTER, Tag.TAG_COMPOUND);
        String id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(drop.getItem()).toString();
        for (int k = 0; k < l.size(); k++)
            if (id.equals(idOf(l.getCompound(k)))) return true;
        return false;
    }
}
