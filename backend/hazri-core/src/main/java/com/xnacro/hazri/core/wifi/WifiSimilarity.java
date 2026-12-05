package com.xnacro.hazri.core.wifi;

import com.xnacro.hazri.core.model.WifiScan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Computes weighted Jaccard similarity between a room's Wi-Fi baseline and a student's scan (§5.4).
 */
public final class WifiSimilarity {

    private WifiSimilarity() {
    }

    /**
     * Computes weighted Jaccard similarity over the union of hashed BSSIDs with weight max(0, rssi + 95).
     * Returns NaN if no recent valid student scans remain after filtering by {@code maxScanAgeMs}.
     */
    public static double weightedJaccard(
            Map<String, Integer> baseline,
            List<WifiScan> studentScans,
            long maxScanAgeMs
    ) {
        if (baseline == null || baseline.isEmpty() || studentScans == null) {
            return Double.NaN;
        }
        Map<String, Integer> recent = new HashMap<>();
        for (WifiScan scan : studentScans) {
            if (scan.ageMs() <= maxScanAgeMs) {
                recent.merge(scan.hashedBssid(), scan.rssiDbm(), Math::max);
            }
        }
        if (recent.isEmpty()) {
            return Double.NaN;
        }

        Set<String> union = new HashSet<>(baseline.keySet());
        union.addAll(recent.keySet());

        double sumMin = 0.0;
        double sumMax = 0.0;
        for (String bssid : union) {
            double baseWeight = weight(baseline.get(bssid));
            double scanWeight = weight(recent.get(bssid));
            sumMin += Math.min(baseWeight, scanWeight);
            sumMax += Math.max(baseWeight, scanWeight);
        }
        if (sumMax == 0.0) {
            return 0.0;
        }
        return sumMin / sumMax;
    }

    private static double weight(Integer rssi) {
        if (rssi == null) {
            return 0.0;
        }
        return Math.max(0.0, rssi + 95.0);
    }
}
