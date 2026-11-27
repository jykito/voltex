package com.jykito.industrialcore.menu;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

/**
 * Accelerator menu. Slots: 0..7 the input ring, 8 output, 9 Phase Lock, 10 the coil (both in the window's side bays).
 * The core's numbers sync through ContainerData(13). The magnet has no tanks (no recipe of it takes a fluid).
 */
public class ElectromagnetMenu extends MachineMenu {
    public final ElectromagnetCoreBlockEntity blockEntity;
    private final ContainerData data;

    // 8 input slots in a ring round the output (the recipe takes them in any order)
    private static final int[][] INPUTS = {
        {120, 22}, {97, 31}, {84, 52}, {97, 73},   // blue (A)
        {143, 31}, {156, 52}, {143, 73}, {120, 82} // red (B)
    };
    private static final int MACHINE_SLOTS = 11;

    public ElectromagnetMenu(int id, Inventory inv, FriendlyByteBuf extra) {
        this(id, inv, inv.player.level().getBlockEntity(extra.readBlockPos()), new SimpleContainerData(13));
    }

    public ElectromagnetMenu(int id, Inventory inv, BlockEntity entity, ContainerData data) {
        super(ModMenuTypes.ELECTROMAGNET_MENU.get(), id);
        this.blockEntity = (ElectromagnetCoreBlockEntity) entity;
        this.data = data;
        var h = this.blockEntity.getItemHandler();

        for (int i = 0; i < 8; i++) this.addSlot(new SlotItemHandler(h, i, INPUTS[i][0], INPUTS[i][1]));

        this.addSlot(new SlotItemHandler(h, 8, 120, 52) {            // output
            @Override public boolean mayPlace(@NotNull ItemStack stack) { return false; }
        });
        // Phase Lock in the resonance bay (right), the coil in the coil bay (left), under the bays' titles.
        this.addSlot(new SlotItemHandler(h, 9, 197, 29) {            // upgrade: Phase Lock (auto x2)
            @Override public boolean mayPlace(@NotNull ItemStack stack) {
                return stack.getItem() == com.jykito.industrialcore.item.ModItems.PHASE_LOCK_UPGRADE.get();
            }
        });
        this.addSlot(new SlotItemHandler(h, 10, 43, 29) {            // coil: insert/remove (read by the core)
            @Override public boolean mayPlace(@NotNull ItemStack stack) {
                return stack.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem;
            }
            @Override public int getMaxStackSize() { return 1; }
        });

        addPlayerInventory(inv, 44, 143);

        addDataSlots(data);
    }

    public int getProgress()    { return data.get(0); }   // craft tick
    public int getMaxProgress() { return data.get(1); }   // craft length
    public int getInstability() { return data.get(6); }   // 0..100 %
    public boolean isWorking()  { return data.get(7) != 0; }
    public boolean isDoubling() { return data.get(8) != 0; }  // resonance charge full -> x2
    public int getResonanceTarget() { return data.get(9); }   // 0..100 drifting target
    public int getResonanceCharge() { return data.get(10); }  // 0..100 resonance charge
    public int getThrottle()        { return data.get(11); }  // 0..100 throttle position
    public int getQuench()          { return data.get(12); }  // 50..110 quench threshold (above 100 the coil cannot quench)
    public int getCoilTier() {   // from the coil slot (10), synced by the container, for the coil bay
        var c = slots.get(10).getItem();
        return c.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem m ? m.getTier() : 0;
    }
    /** The inserted coil's base crafting speed (1.0 / 1.3 / 1.6), 0 without a coil. */
    public float getCoilSpeed() {
        var c = slots.get(10).getItem();
        return c.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem m ? m.getCraftSpeed() : 0f;
    }

    public int getEnergyStored() { return unpack(data.get(2), data.get(3)); }
    public int getMaxEnergy()    { return unpack(data.get(4), data.get(5)); }

    public int getScaledEnergy() {
        int energy = unpack(data.get(2), data.get(3));
        int maxEnergy = unpack(data.get(4), data.get(5));
        int energyBarSize = 110;
        return maxEnergy != 0 && energy != 0 ? energy * energyBarSize / maxEnergy : 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot sourceSlot = slots.get(index);
        if (sourceSlot == null || !sourceSlot.hasItem()) return ItemStack.EMPTY;
        ItemStack sourceStack = sourceSlot.getItem();
        ItemStack copyStack = sourceStack.copy();
        final int INV_END = MACHINE_SLOTS + 36;

        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(sourceStack, MACHINE_SLOTS, INV_END, true)) return ItemStack.EMPTY;
        } else if (sourceStack.getItem() instanceof com.jykito.industrialcore.item.custom.MagnetCoilItem) {
            if (!moveItemStackTo(sourceStack, 10, 11, false)) return ItemStack.EMPTY; // coil -> slot 10
        } else {
            if (!moveItemStackTo(sourceStack, 0, 8, false)) return ItemStack.EMPTY; // everything else -> inputs 0..7
        }

        if (sourceStack.getCount() == 0) sourceSlot.set(ItemStack.EMPTY);
        else sourceSlot.setChanged();
        sourceSlot.onTake(player, sourceStack);
        return copyStack;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.getLevel() == null) return false;
        // the window stays open within 8 blocks of the core
        BlockPos core = blockEntity.getBlockPos();
        return player.distanceToSqr(core.getX() + 0.5, core.getY() + 0.5, core.getZ() + 0.5) <= 64.0;
    }
}
