package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.menu.AssemblyTableMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: a ghost cell of the drill filter list in the assembly table was set (empty stack = cleared). */
public class ModuleFilterPacket implements CustomPacketPayload {
    public static final Type<ModuleFilterPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "module_filter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ModuleFilterPacket> STREAM_CODEC =
            StreamCodec.ofMember(ModuleFilterPacket::toBytes, ModuleFilterPacket::new);

    @Override
    public Type<ModuleFilterPacket> type() { return TYPE; }

    private final int cell;
    private final ItemStack ghost;

    public ModuleFilterPacket(int cell, ItemStack ghost) {
        this.cell = cell; this.ghost = ghost;
    }

    public ModuleFilterPacket(RegistryFriendlyByteBuf buf) {
        cell = buf.readByte(); ghost = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
    }

    public void toBytes(RegistryFriendlyByteBuf buf) {
        buf.writeByte(cell); ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, ghost);
    }

    public void handle(IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof AssemblyTableMenu menu)
                menu.applyFilter(cell, ghost.isEmpty() ? ItemStack.EMPTY : ghost.copyWithCount(1));
        });
    }
}
