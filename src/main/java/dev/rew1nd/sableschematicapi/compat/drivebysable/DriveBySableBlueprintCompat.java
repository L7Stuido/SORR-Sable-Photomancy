package dev.rew1nd.sableschematicapi.compat.drivebysable;

import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEventRegistry;

public final class DriveBySableBlueprintCompat {
    private static boolean registered;

    private DriveBySableBlueprintCompat() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        SableBlueprintEventRegistry.register(new DriveBySableBlueprintEvent());
        registered = true;
        SableSchematicApi.LOGGER.info("Registered Drive-By-Sable blueprint compatibility event");
    }
}
