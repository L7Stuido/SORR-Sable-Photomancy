package net.neoforged.neoforge.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class PacketDistributor {
    public static CustomPacketPayload last;
    public static void sendToServer(CustomPacketPayload first, CustomPacketPayload... rest) {
        if (rest.length != 0) throw new AssertionError("extra packet");
        last = first;
    }
}
