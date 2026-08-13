package dev.rew1nd.sableschematicapi.compat.gunwood;

import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEventRegistry;

public final class GunwoodBlueprintCompat {
    private static boolean registered;

    private GunwoodBlueprintCompat() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        SableBlueprintEventRegistry.register(new GunwoodBlueprintEvent());
        registered = true;
        SableSchematicApi.LOGGER.info("Registered Gunwood painted-block blueprint compatibility");
    }
}
