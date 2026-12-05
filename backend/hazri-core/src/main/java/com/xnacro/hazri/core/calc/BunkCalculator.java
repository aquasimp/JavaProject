package com.xnacro.hazri.core.calc;

/**
 * Exact integer-math attendance percentage and bunk / catch-up calculator (Appendix C).
 */
public final class BunkCalculator {

    /**
     * Immutable summary of a student's attendance standing for a course.
     */
    public record BunkSummary(
            int heldSessions,
            int attendedSessions,
            int thresholdPercent,
            double percentage,
            boolean safe,
            boolean recoverable,
            int classesCanMiss,
            int classesMustAttend
    ) {
    }

    private BunkCalculator() {
    }

    /**
     * Computes attendance percentage, safe bunk allowance, or required consecutive classes.
     */
    public static BunkSummary calculate(int heldSessions, int attendedSessions, int thresholdPercent) {
        if (heldSessions < 0 || attendedSessions < 0 || attendedSessions > heldSessions) {
            throw new IllegalArgumentException("Invalid held/attended counts");
        }
        if (thresholdPercent < 1 || thresholdPercent > 100) {
            throw new IllegalArgumentException("thresholdPercent must be in [1, 100]");
        }

        double pct = heldSessions == 0 ? 100.0 : (attendedSessions * 100.0) / heldSessions;
        long left = 100L * attendedSessions;
        long right = (long) thresholdPercent * heldSessions;

        if (left >= right) {
            int canMiss = (int) ((left - right) / thresholdPercent);
            return new BunkSummary(heldSessions, attendedSessions, thresholdPercent, pct,
                    true, true, canMiss, 0);
        }

        if (thresholdPercent == 100) {
            return new BunkSummary(heldSessions, attendedSessions, thresholdPercent, pct,
                    false, false, 0, -1);
        }

        long deficit = right - left;
        long step = 100L - thresholdPercent;
        int mustAttend = (int) ((deficit + step - 1L) / step);
        return new BunkSummary(heldSessions, attendedSessions, thresholdPercent, pct,
                false, true, 0, mustAttend);
    }
}
