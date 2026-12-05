package com.xnacro.hazri.core.geo;

import com.xnacro.hazri.core.model.GeoPoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Pure geographic math utilities using the WGS84 mean earth radius (6,371,008.8 m).
 */
public final class GeoMath {

    public static final double EARTH_RADIUS_METERS = 6_371_008.8;

    private GeoMath() {
    }

    /**
     * Computes great-circle distance in meters using the Haversine formula (Appendix C).
     */
    public static double haversineMeters(GeoPoint a, GeoPoint b) {
        Objects.requireNonNull(a, "a is required");
        Objects.requireNonNull(b, "b is required");

        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double deltaLat = Math.toRadians(b.latitude() - a.latitude());
        double deltaLon = Math.toRadians(b.longitude() - a.longitude());

        double sinHalfLat = Math.sin(deltaLat / 2.0);
        double sinHalfLon = Math.sin(deltaLon / 2.0);

        double h = sinHalfLat * sinHalfLat
                + Math.cos(lat1) * Math.cos(lat2) * sinHalfLon * sinHalfLon;
        // Clamp against tiny floating-point overshoot above 1.0
        double clamped = Math.min(1.0, Math.max(0.0, h));
        double c = 2.0 * Math.atan2(Math.sqrt(clamped), Math.sqrt(1.0 - clamped));
        return EARTH_RADIUS_METERS * c;
    }

    /**
     * Computes the median of a non-empty list of numbers without mutating the caller's list.
     */
    public static double median(List<Double> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("values must not be empty");
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        if ((n & 1) == 1) {
            return sorted.get(n / 2);
        }
        return (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }
}
