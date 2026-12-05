package com.xnacro.hazri.core.model;

/**
 * Encapsulated non-negative aggregate risk score with threshold helpers.
 */
public final class RiskScore implements Comparable<RiskScore> {

    public static final RiskScore ZERO = new RiskScore(0);

    private final int value;

    public RiskScore(int value) {
        if (value < 0) {
            throw new IllegalArgumentException("RiskScore cannot be negative: " + value);
        }
        this.value = value;
    }

    public int value() {
        return value;
    }

    public RiskScore plus(int points) {
        if (points < 0) {
            throw new IllegalArgumentException("Cannot add negative risk points: " + points);
        }
        return new RiskScore(this.value + points);
    }

    public boolean reaches(int threshold) {
        return this.value >= threshold;
    }

    @Override
    public int compareTo(RiskScore other) {
        return Integer.compare(this.value, other.value);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof RiskScore other)) {
            return false;
        }
        return this.value == other.value;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(value);
    }

    @Override
    public String toString() {
        return Integer.toString(value);
    }
}
