package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.menu.AssemblyTableMenu;
import com.jykito.industrialcore.module.ModuleData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: a module control was changed. The module is found by where its item is (the assembly table's niche,
 * a hand, or a worn armor slot) and its module slot; op 0 switches it on/off, op 1 sets its slider value or mode.
 */
public class ModuleSettingPacket {
    public static final int TABLE = 0, HAND = 1, WORN = 2;
    private static final EquipmentSlot[] WORN_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final int where, sub, slot, op, value;

    public ModuleSettingPacket(int where, int sub, int slot, int op, int value) {
        this.where = where; this.sub = sub; this.slot = slot; this.op = op; this.value = value;
    }

    public ModuleSettingPacket(FriendlyByteBuf buf) {
        where = buf.readByte(); sub = buf.readByte(); slot = buf.readByte(); op = buf.readByte(); value = buf.readVarInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeByte(where); buf.writeByte(sub); buf.writeByte(slot); buf.writeByte(op); buf.writeVarInt(value);
    }

    /** Applies a setting to the module in a host's slot (used by the server and by the client's prediction). */
    public static void apply(ItemStack host, int slot, int op, int value) {
        if (!ModuleData.isHost(host) || slot < 0 || slot >= ModuleData.slotCount(host)) return;
        ItemStack m = ModuleData.get(host, slot);
        if (m.isEmpty()) return;
        if (op == 0) ModuleData.setOn(m, value != 0); else ModuleData.setValue(m, value);
        ModuleData.set(host, slot, m);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            switch (where) {
                case TABLE -> {
                    if (player.containerMenu instanceof AssemblyTableMenu menu) menu.applySetting(slot, op, value);
                }
                case HAND -> {
                    if (sub >= 0 && sub < 2) apply(player.getItemInHand(InteractionHand.values()[sub]), slot, op, value);
                }
                case WORN -> {
                    if (sub >= 0 && sub < 4) apply(player.getItemBySlot(WORN_SLOTS[sub]), slot, op, value);
                }
                default -> {}
            }
        });
        return true;
    }
}
