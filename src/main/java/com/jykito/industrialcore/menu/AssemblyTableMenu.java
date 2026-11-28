package com.jykito.industrialcore.menu;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.module.ArmorModuleItem;
import com.jykito.industrialcore.module.DrillModule;
import com.jykito.industrialcore.module.DrillModuleItem;
import com.jykito.industrialcore.module.DrillModules;
import com.jykito.industrialcore.module.ModuleData;
import com.jykito.industrialcore.module.SuitEnergy;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The assembly table window. Slot 0 is the niche (an armor piece or a drill); slots 1..5 are the module slots of
 * whatever lies there, as many active as the item has. The module slots read and write the item's own module list
 * (see {@link ModuleData}), so the boards always travel with the item and nothing is kept in the table: the niche
 * item goes back to the player when the window closes, like the crafting table's grid.
 */
public class AssemblyTableMenu extends MachineMenu {

    public static final int MODULE_SLOTS = 5;
    /** Window coordinates of the niche's menu slot and of the first module slot's item (rows step 22). */
    public static final int NICHE_X = 30, NICHE_Y = 40, MODULE_X = 75, MODULE_Y = 25, ROW = 22;
    private static final int INV_START = 1 + MODULE_SLOTS;

    private final ContainerLevelAccess access;
    private final Player player;
    private final SimpleContainer niche = new SimpleContainer(1) {
        @Override public int getMaxStackSize() { return 1; }
    };
    private final Container modules = new ModuleContainer();
    public final NicheSlot nicheSlot;

    public AssemblyTableMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL);
    }

    public AssemblyTableMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(ModMenuTypes.ASSEMBLY_TABLE_MENU.get(), id);
        this.access = access;
        this.player = inv.player;
        nicheSlot = (NicheSlot) addSlot(new NicheSlot(niche, 0, NICHE_X, NICHE_Y));
        for (int k = 0; k < MODULE_SLOTS; k++) addSlot(new ModuleSlot(modules, k, MODULE_X, MODULE_Y + ROW * k));
        addPlayerInventory(inv, 38, 150);
    }

    /** The item in the niche (the live stack: edits show at once). */
    public ItemStack host() { return niche.getItem(0); }

    public int moduleCount() { return ModuleData.slotCount(host()); }

    /** Called after any change of the host's modules: drill enchantments follow, a suit piece's store is re-clamped. */
    public void modulesChanged(ItemStack host) {
        if (ModuleData.isDrill(host)) DrillModules.syncEnchantments(host, player.level().registryAccess());
        else if (ModuleData.isSuitPiece(host)) SuitEnergy.set(host, SuitEnergy.get(host));
    }

    // ── settings sent by the screen (ModuleSettingPacket / ModuleFilterPacket, and the screen's own prediction) ──

    public void applySetting(int slot, int op, int value) {
        ItemStack host = host();
        ItemStack m = ModuleData.get(host, slot);
        if (m.isEmpty()) return;
        if (op == 0) ModuleData.setOn(m, value != 0); else ModuleData.setValue(m, value);
        ModuleData.set(host, slot, m);
        niche.setChanged();
    }

    public void applyFilter(int cell, ItemStack ghost) {
        if (cell < 0 || cell >= DrillModule.FILTER_CELLS) return;
        ItemStack host = host();
        if (!ModuleData.isDrill(host)) return;
        ItemStack m = ModuleData.get(host, DrillModule.FILTER.slot);
        if (m.isEmpty()) return;
        ModuleData.setFilterCell(m, cell, ghost);
        ModuleData.set(host, DrillModule.FILTER.slot, m);
        niche.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.ASSEMBLY_TABLE.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, niche));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < INV_START) {
            // the niche or a module slot -> the player inventory
            if (!moveItemStackTo(stack, INV_START, slots.size(), true)) return ItemStack.EMPTY;
            slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);   // a module slot must be written back through its container
            return copy;
        }
        if (ModuleData.isHost(stack) && !nicheSlot.hasItem()) {
            nicheSlot.set(stack.split(1));
            slot.setChanged();
            return ItemStack.EMPTY;
        }
        if (stack.getItem() instanceof ArmorModuleItem || stack.getItem() instanceof DrillModuleItem) {
            for (int k = 0; k < MODULE_SLOTS; k++) {
                Slot s = slots.get(1 + k);
                if (s.isActive() && !s.hasItem() && s.mayPlace(stack)) {
                    s.set(stack.split(1));
                    slot.setChanged();
                    return stack.isEmpty() ? ItemStack.EMPTY : copy;
                }
            }
            return ItemStack.EMPTY;
        }
        // inside the player inventory: main <-> hotbar
        int hotbar = slots.size() - 9;
        if (index < hotbar ? !moveItemStackTo(stack, hotbar, slots.size(), false) : !moveItemStackTo(stack, INV_START, hotbar, false))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }

    /** The niche: one armor piece or drill. The screen draws it large and handles its clicks itself. */
    public static class NicheSlot extends Slot {
        /** Set by the screen: the vanilla 16x16 render and hover are replaced by the big niche. */
        public boolean customRender;

        NicheSlot(Container c, int i, int x, int y) { super(c, i, x, y); }

        @Override public boolean mayPlace(ItemStack stack) { return ModuleData.isHost(stack); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean isActive() { return !customRender; }
    }

    /** A module slot: active while the niche item has that many slots, takes one board it accepts. */
    public class ModuleSlot extends Slot {
        public final int module;

        ModuleSlot(Container c, int k, int x, int y) { super(c, k, x, y); this.module = k; }

        @Override public boolean isActive() { return module < moduleCount(); }
        @Override public boolean mayPlace(ItemStack stack) { return isActive() && ModuleData.accepts(host(), module, stack); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean mayPickup(Player player) { return isActive(); }
    }

    /** The host's module list seen as a container (reads build stacks; every write goes straight into the host). */
    private class ModuleContainer implements Container {
        @Override public int getContainerSize() { return MODULE_SLOTS; }
        @Override public boolean isEmpty() { return !ModuleData.hasAny(host()); }
        @Override public ItemStack getItem(int k) { return ModuleData.get(host(), k); }

        @Override
        public ItemStack removeItem(int k, int n) {
            ItemStack m = getItem(k);
            if (m.isEmpty() || n <= 0) return ItemStack.EMPTY;
            setItem(k, ItemStack.EMPTY);
            return m;
        }

        @Override public ItemStack removeItemNoUpdate(int k) { return removeItem(k, 1); }

        @Override
        public void setItem(int k, ItemStack stack) {
            ItemStack host = host();
            if (host.isEmpty()) return;
            ModuleData.set(host, k, stack);
            modulesChanged(host);
            niche.setChanged();
        }

        @Override public int getMaxStackSize() { return 1; }
        @Override public void setChanged() { niche.setChanged(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() {}
    }
}
