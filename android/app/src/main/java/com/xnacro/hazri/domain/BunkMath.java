package com.xnacro.hazri.domain;

/**
 * Pure Java integer-math bunk / catch-up calculator mirroring Appendix C for offline/UI previews.
 */
public final class BunkMath {

    public static final class Summary {
        public final int held;
        public final int attended;
        public final int thresholdPercent;
        public final double percentage;
        public final boolean safe;
        public final boolean recoverable;
        public final int classesCanMiss;
        public final int classesMustAttend;

        public Summary(
                int held,
                int attended,
                int thresholdPercent,
                double percentage,
                boolean safe,
                boolean recoverable,
                int classesCanMiss,
                int classesMustAttend
        ) {
            this.held = held;
            this.attended = attended;
            this.thresholdPercent = thresholdPercent;
            this.percentage = percentage;
            this.safe = safe;
            this.recoverable = recoverable;
            this.classesCanMiss = classesCanMiss;
            this.classesMustAttend = classesMustAttend;
        }
    }

    private BunkMath() {
    }

    public static Summary calculate(int held, int attended, int thresholdPercent) {
        if (held < 0 || attended < 0 || attended > held) {
            throw new IllegalArgumentException("Held and attended counts are invalid");
        }
        if (thresholdPercent < 1 || thresholdPercent > 100) {
            throw new IllegalArgumentException("Target threshold must be between 1 and 100");
        }
        double pct = held == 0 ? 100.0 : (attended * 100.0) / held;
        long left = 100L * attended;
        long right = (long) thresholdPercent * held;
        if (left >= right) {
            int canMiss = (int) ((left - right) / thresholdPercent);
            return new Summary(held, attended, thresholdPercent, pct, true, true, canMiss, 0);
        }
        if (thresholdPercent == 100) {
            return new Summary(held, attended, thresholdPercent, pct, false, false, 0, -1);
        }
        long deficit = right - left;
        long step = 100L - thresholdPercent;
        int mustAttend = (int) ((deficit + step - 1L) / step);
        return new Summary(held, attended, thresholdPercent, pct, false, true, 0, mustAttend);
    }
}
