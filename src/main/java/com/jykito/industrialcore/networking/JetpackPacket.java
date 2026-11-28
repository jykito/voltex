package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.module.ArmorModuleEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: what the player's jetpack is doing (0 off, 1 thrust, 2 hover). Movement is the client's; the server
 * only charges the energy for it and keeps the fall distance at zero (ArmorModuleEvents).
 */
public class JetpackPacket {
    private final int state;

    public JetpackPacket(int state) { this.state = state; }

    public JetpackPacket(FriendlyByteBuf buf) { state = buf.readByte(); }

    public void toBytes(FriendlyByteBuf buf) { buf.writeByte(state); }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) ArmorModuleEvents.setJetpack(player, Math.max(0, Math.min(2, state)));
        });
        return true;
    }
}
