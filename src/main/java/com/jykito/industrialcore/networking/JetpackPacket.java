package com.jykito.industrialcore.networking;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.module.ArmorModuleEvents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> server: what the player's jetpack is doing (0 off, 1 thrust, 2 hover). Movement is the client's; the server
 * only charges the energy for it and keeps the fall distance at zero (ArmorModuleEvents).
 */
public class JetpackPacket implements CustomPacketPayload {
    public static final Type<JetpackPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "jetpack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JetpackPacket> STREAM_CODEC =
            StreamCodec.ofMember(JetpackPacket::toBytes, JetpackPacket::new);

    @Override
    public Type<JetpackPacket> type() { return TYPE; }

    private final int state;

    public JetpackPacket(int state) { this.state = state; }

    public JetpackPacket(RegistryFriendlyByteBuf buf) { state = buf.readByte(); }

    public void toBytes(RegistryFriendlyByteBuf buf) { buf.writeByte(state); }

    public void handle(IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) ArmorModuleEvents.setJetpack(player, Math.max(0, Math.min(2, state)));
        });
    }
}
