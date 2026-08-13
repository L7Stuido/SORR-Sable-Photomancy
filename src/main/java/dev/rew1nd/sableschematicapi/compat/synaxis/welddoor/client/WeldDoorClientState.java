package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor.client;

import com.verr1.synaxis.foundation.gizmo.client.ClientEngageGizmoManager;
import dev.rew1nd.sableschematicapi.compat.synaxis.welddoor.WeldDoorCurve;
import dev.rew1nd.sableschematicapi.network.SableSchematicApiPackets;
import net.minecraft.network.chat.Component;

/** Client-only pending state for the currently edited Synaxis weld. */
public final class WeldDoorClientState {
    private static boolean enabled;
    private static WeldDoorCurve curve = WeldDoorCurve.LINEAR;
    private static double curveX1 = 0.25D;
    private static double curveY1 = 0.10D;
    private static double curveX2 = 0.25D;
    private static double curveY2 = 1.00D;

    private WeldDoorClientState() {
    }

    public static void resetLocal() {
        enabled = false;
        curve = WeldDoorCurve.LINEAR;
        curveX1 = 0.25D;
        curveY1 = 0.10D;
        curveX2 = 0.25D;
        curveY2 = 1.00D;
    }

    public static void toggle() {
        if (!supported()) {
            return;
        }

        // Keep Door Mode usable even when the native limit toggle is still off.
        // The weld payload must contain a limit, so enable Synaxis' limit first.
        if (!ClientEngageGizmoManager.constraintLimitEnabled()) {
            ClientEngageGizmoManager.toggleConstraintLimit();
        }
        if (!ClientEngageGizmoManager.constraintLimitEnabled()) {
            return;
        }

        enabled = !enabled;
        sendSettings();
    }

    public static Component curveLabel() {
        return Component.translatable("gui.sable_schematic_api.weld_door.curve." + curve.name().toLowerCase(java.util.Locale.ROOT));
    }

    public static void cycleCurve() {
        final WeldDoorCurve[] values = WeldDoorCurve.values();
        curve = values[(curve.ordinal() + 1) % values.length];
        sendSettings();
    }

    public static boolean customCurve() {
        return curve == WeldDoorCurve.CUSTOM;
    }

    public static String curveValue(final int index) {
        final double value = switch (index) {
            case 0 -> curveX1;
            case 1 -> curveY1;
            case 2 -> curveX2;
            default -> curveY2;
        };
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    public static void setCurveValue(final int index, final String text) {
        try {
            final double value = Math.max(0.0D, Math.min(1.0D, Double.parseDouble(text)));
            switch (index) {
                case 0 -> curveX1 = value;
                case 1 -> curveY1 = value;
                case 2 -> curveX2 = value;
                default -> curveY2 = value;
            }
            sendSettings();
        } catch (NumberFormatException ignored) {
            // Keep the last valid curve value while the field is being edited.
        }
    }

    private static void sendSettings() {
        SableSchematicApiPackets.sendWeldDoorMode(enabled, curve.ordinal(), curveX1, curveY1, curveX2, curveY2);
    }

    public static Component label() {
        if (!supported() || !ClientEngageGizmoManager.constraintLimitEnabled()) {
            return Component.translatable("gui.sable_schematic_api.weld_door.requires_limit");
        }
        return Component.translatable(enabled
                ? "gui.sable_schematic_api.weld_door.enabled"
                : "gui.sable_schematic_api.weld_door.disabled");
    }

    public static boolean available() {
        return supported();
    }

    public static boolean supported() {
        return ClientEngageGizmoManager.constraintModeSupportsLimit();
    }
}
