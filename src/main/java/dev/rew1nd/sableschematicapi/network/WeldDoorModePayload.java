package dev.rew1nd.sableschematicapi.network;

import dev.rew1nd.sableschematicapi.SableSchematicApi;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sets whether the weld currently being configured should be registered as a door. */
public record WeldDoorModePayload(boolean enabled, int curve,
                                  double curveX1, double curveY1,
                                  double curveX2, double curveY2) implements CustomPacketPayload {
    public static final Type<WeldDoorModePayload> TYPE =
            new Type<>(SableSchematicApi.id("weld_door_mode"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WeldDoorModePayload> STREAM_CODEC =
            StreamCodec.ofMember(WeldDoorModePayload::write, WeldDoorModePayload::read);

    private void write(final RegistryFriendlyByteBuf buffer) {
        buffer.writeBoolean(this.enabled);
        buffer.writeVarInt(this.curve);
        buffer.writeDouble(this.curveX1);
        buffer.writeDouble(this.curveY1);
        buffer.writeDouble(this.curveX2);
        buffer.writeDouble(this.curveY2);
    }

    private static WeldDoorModePayload read(final RegistryFriendlyByteBuf buffer) {
        return new WeldDoorModePayload(buffer.readBoolean(), buffer.readVarInt(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
