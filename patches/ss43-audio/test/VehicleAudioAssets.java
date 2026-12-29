package com.shanhaii.omiyadashpanels.api;

import net.minecraft.server.level.ServerPlayer;

public final class VehicleAudioAssets {
    public static byte[] offered;
    public static byte[] stored;
    public static int calls;
    public static void offerBlueprint(byte[] data) {
        offered = data;
        calls++;
    }
    public static void register(ServerPlayer player, byte[] data) {
        stored = data;
        calls++;
    }
}
