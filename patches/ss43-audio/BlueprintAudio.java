package dev.rew1nd.sableschematicapi.audio;

import dev.rew1nd.sableschematicapi.network.BlueprintToolServerActions;
import dev.rew1nd.sableschematicapi.survival.manuscript.BlueprintAlias;
import dev.rew1nd.sableschematicapi.survival.manuscript.BlueprintWorldStore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.io.IOException;
import java.lang.reflect.Method;

public final class BlueprintAudio {
    private static final System.Logger LOG = System.getLogger(BlueprintAudio.class.getName());
    private static final String API = "com.shanhaii.omiyadashpanels.api.VehicleAudioAssets";
    private static final Method OFFER = lookup("offerBlueprint", byte[].class);
    private static final Method REGISTER = lookup("register", ServerPlayer.class, byte[].class);

    private BlueprintAudio() {}

    private static Method lookup(String name, Class<?>... types) {
        try {
            return Class.forName(API, false, BlueprintAudio.class.getClassLoader()).getMethod(name, types);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static void call(Method method, Object... args) {
        try {
            method.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            LOG.log(System.Logger.Level.WARNING, "Optional blueprint audio transfer failed: " + method.getName(), failure);
        }
    }

    public static void sent(ResourceLocation action, CompoundTag payload) {
        if (OFFER == null || payload == null) return;
        if (BlueprintToolServerActions.LOAD_BLUEPRINT.equals(action)
                || BlueprintToolServerActions.CAMERA_PLACE_LOCAL.equals(action)
                || BlueprintToolServerActions.BLUEPRINT_TABLE_UPLOAD.equals(action)) {
            offer(payload.getByteArray("data"));
        }
    }

    public static void offer(byte[] compressed) {
        if (OFFER != null && compressed != null && compressed.length != 0) call(OFFER, (Object) compressed);
    }

    public static boolean table(boolean accepted, ServerPlayer player, byte[] stored) {
        if (accepted && REGISTER != null) call(REGISTER, player, stored);
        return accepted;
    }

    public static void filled(ServerPlayer player, BlueprintAlias alias) {
        if (REGISTER == null) return;
        // Both approved overwrite and unchanged-file paths have installed the alias here.
        try {
            call(REGISTER, player, BlueprintWorldStore.readBytes(player.server, alias));
        } catch (IOException | RuntimeException | LinkageError failure) {
            LOG.log(System.Logger.Level.WARNING, "Could not read approved manuscript for audio", failure);
        }
    }
}
