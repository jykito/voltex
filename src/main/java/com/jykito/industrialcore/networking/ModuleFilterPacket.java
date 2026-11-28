package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.menu.AssemblyTableMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: a ghost cell of the drill filter list in the assembly table was set (empty stack = cleared). */
public class ModuleFilterPacket {
    private final int cell;
    private final ItemStack ghost;

    public ModuleFilterPacket(int cell, ItemStack ghost) {
        this.cell = cell; this.ghost = ghost;
    }

    public ModuleFilterPacket(FriendlyByteBuf buf) {
        cell = buf.readByte(); ghost = buf.readItem();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeByte(cell); buf.writeItem(ghost);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null && player.containerMenu instanceof AssemblyTableMenu menu)
                menu.applyFilter(cell, ghost.isEmpty() ? ItemStack.EMPTY : ghost.copyWithCount(1));
        });
        return true;
    }
}
