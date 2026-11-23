package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import com.jykito.industrialcore.menu.ItemFluidPortMenu;
import com.jykito.industrialcore.menu.MachineMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Chemical port window: the chemical tanks over the slot grid of the regular port window, the auto-exchange button and the
 * upgrade slot in their usual places. The tanks are drawn from the block synced to the client.
 */
public class ChemicalPortMenu extends MachineMenu {

    public static final int UPGRADE_X = ItemFluidPortMenu.UPGRADE_X, UPGRADE_Y = ItemFluidPortMenu.UPGRADE_Y;
    private static final int UPGRADE_SLOT = 0, PLAYER_START = 1, PLAYER_END = PLAYER_START + 36;

    /** The only button: auto-exchange, with the same id as in the regular port window. */
    public static final int BTN_AUTO = ItemFluidPortMenu.BTN_AUTO;

    public final ChemicalPortBlockEntity blockEntity;
    private final ContainerData data;

    public ChemicalPortMenu(int id, Inventory inv, FriendlyByteBuf extra) {
        this(id, inv, (ChemicalPortBlockEntity) inv.player.level().getBlockEntity(extra.readBlockPos()),
                new SimpleContainerData(ChemicalPortBlockEntity.DATA_COUNT));
    }

    public ChemicalPortMenu(int id, Inventory inv, ChemicalPortBlockEntity be, ContainerData data) {
        super(ChemicalPortContent.CHEMICAL_PORT_MENU.get(), id);
        this.blockEntity = be;
        this.data = data;
        addSlot(new SlotItemHandler(be.getUpgrade(), 0, UPGRADE_X, UPGRADE_Y));
        addPlayerInventory(inv, 44, 133);
        addDataSlots(data);
    }

    public boolean isOutput() { return blockEntity.isOutput(); }
    public int getTier()      { return data.get(0); }
    public boolean isAuto()   { return data.get(1) == 1; }
    /** Open tanks at the current upgrade, 1 to {@link PortUpgradeItem#MAX_TANKS}. */
    public int openTanks()    { return Math.max(1, Math.min(PortUpgradeItem.MAX_TANKS, blockEntity.tankCount(getTier()))); }
    /** Volume of one tank, mB. */
    public long getCapacity() { return PortUpgradeItem.chemical(getTier()); }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BTN_AUTO) { blockEntity.toggleAuto(); return true; }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack ret = stack.copy();

        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else if (stack.getItem() instanceof PortUpgradeItem) {
            if (!moveItemStackTo(stack, UPGRADE_SLOT, UPGRADE_SLOT + 1, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == ret.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return ret;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                player, blockEntity.getBlockState().getBlock());
    }
}
