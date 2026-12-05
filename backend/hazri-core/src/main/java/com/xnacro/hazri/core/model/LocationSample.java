package com.xnacro.hazri.core.model;

import java.util.Objects;

/**
 * Single client-reported GPS/network location sample collected during marking.
 */
public record LocationSample(
        GeoPoint point,
        double accuracyM,
        long ageMs,
        boolean mock,
        String provider,
        long elapsedRealtimeNanos
) implements Comparable<LocationSample> {

    public LocationSample {
        Objects.requireNonNull(point, "point is required");
        if (Double.isNaN(accuracyM) || Double.isInfinite(accuracyM) || accuracyM < 0.0) {
            throw new IllegalArgumentException("accuracyM must be non-negative");
        }
        if (ageMs < 0L) {
            throw new IllegalArgumentException("ageMs must be non-negative");
        }
        provider = provider == null ? "unknown" : provider;
    }

    public LocationSample(
            double lat,
            double lng,
            double accuracyM,
            long ageMs,
            boolean mock,
            String provider,
            long elapsedRealtimeNanos
    ) {
        this(new GeoPoint(lat, lng), accuracyM, ageMs, mock, provider, elapsedRealtimeNanos);
    }

    @Override
    public int compareTo(LocationSample other) {
        return Long.compare(this.elapsedRealtimeNanos, other.elapsedRealtimeNanos);
    }
}
