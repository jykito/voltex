package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.menu.AssemblyTableMenu;
import com.jykito.industrialcore.module.ModuleData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> server: a module control was changed. The module is found by where its item is (the assembly table's niche,
 * a hand, or a worn armor slot) and its module slot; op 0 switches it on/off, op 1 sets its slider value or mode.
 */
public class ModuleSettingPacket implements CustomPacketPayload {
    public static final Type<ModuleSettingPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "module_setting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ModuleSettingPacket> STREAM_CODEC =
            StreamCodec.ofMember(ModuleSettingPacket::toBytes, ModuleSettingPacket::new);

    @Override
    public Type<ModuleSettingPacket> type() { return TYPE; }

    public static final int TABLE = 0, HAND = 1, WORN = 2;
    private static final EquipmentSlot[] WORN_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final int where, sub, slot, op, value;

    public ModuleSettingPacket(int where, int sub, int slot, int op, int value) {
        this.where = where; this.sub = sub; this.slot = slot; this.op = op; this.value = value;
    }

    public ModuleSettingPacket(RegistryFriendlyByteBuf buf) {
        where = buf.readByte(); sub = buf.readByte(); slot = buf.readByte(); op = buf.readByte(); value = buf.readVarInt();
    }

    public void toBytes(RegistryFriendlyByteBuf buf) {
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

    public void handle(IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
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
    }
}
