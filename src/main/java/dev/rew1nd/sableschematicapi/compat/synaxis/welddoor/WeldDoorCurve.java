package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor;

/** Easing curves used while a weld door travels between its two limits. */
public enum WeldDoorCurve {
    LINEAR,
    BEZIER,
    CUSTOM;

    private static final double DEFAULT_X1 = 0.25D;
    private static final double DEFAULT_Y1 = 0.10D;
    private static final double DEFAULT_X2 = 0.25D;
    private static final double DEFAULT_Y2 = 1.00D;

    public static WeldDoorCurve fromOrdinal(final int ordinal) {
        final WeldDoorCurve[] values = values();
        return ordinal < 0 || ordinal >= values.length ? LINEAR : values[ordinal];
    }

    public double apply(final double input,
                        final double x1,
                        final double y1,
                        final double x2,
                        final double y2) {
        final double t = clamp(input);
        if (this == LINEAR) {
            return t;
        }

        final double p1x = this == BEZIER ? DEFAULT_X1 : clamp(x1);
        final double p1y = this == BEZIER ? DEFAULT_Y1 : clamp(y1);
        final double p2x = this == BEZIER ? DEFAULT_X2 : clamp(x2);
        final double p2y = this == BEZIER ? DEFAULT_Y2 : clamp(y2);

        // Solve the cubic x(t) for the requested time, then evaluate y(t).
        double low = 0.0D;
        double high = 1.0D;
        for (int i = 0; i < 12; i++) {
            final double sample = (low + high) * 0.5D;
            if (cubic(sample, 0.0D, p1x, p2x, 1.0D) < t) {
                low = sample;
            } else {
                high = sample;
            }
        }
        return clamp(cubic((low + high) * 0.5D, 0.0D, p1y, p2y, 1.0D));
    }

    private static double cubic(final double t, final double p0, final double p1,
                                 final double p2, final double p3) {
        final double inverse = 1.0D - t;
        return inverse * inverse * inverse * p0
                + 3.0D * inverse * inverse * t * p1
                + 3.0D * inverse * t * t * p2
                + t * t * t * p3;
    }

    private static double clamp(final double value) {
        return Math.max(0.0D, Math.min(1.0D, Double.isFinite(value) ? value : 0.0D));
    }
}
