package com.xnacro.hazri.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Immutable UTC time window for an attendance session.
 */
public record SessionWindow(Instant openedAt, Instant lateAfter, Instant closesAt) {

    public SessionWindow {
        Objects.requireNonNull(openedAt, "openedAt is required");
        Objects.requireNonNull(lateAfter, "lateAfter is required");
        Objects.requireNonNull(closesAt, "closesAt is required");
        if (lateAfter.isBefore(openedAt)) {
            throw new IllegalArgumentException("lateAfter cannot precede openedAt");
        }
        if (!closesAt.isAfter(openedAt)) {
            throw new IllegalArgumentException("closesAt must be after openedAt");
        }
        if (lateAfter.isAfter(closesAt)) {
            throw new IllegalArgumentException("lateAfter cannot be after closesAt");
        }
    }

    public boolean isWithinMarkingWindow(Instant now) {
        return !now.isBefore(openedAt) && !now.isAfter(closesAt);
    }

    public boolean isLate(Instant now) {
        return now.isAfter(lateAfter) && !now.isAfter(closesAt);
    }
}
