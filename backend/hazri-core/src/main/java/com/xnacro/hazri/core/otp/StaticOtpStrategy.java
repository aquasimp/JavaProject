package com.xnacro.hazri.core.otp;

import com.xnacro.hazri.core.crypto.ConstantTime;

import java.time.Instant;
import java.util.Objects;

/**
 * Strategy implementation for a teacher-regenerated static 6-digit session code.
 * Used when classrooms lack a projector; results in a lower session security level.
 */
public final class StaticOtpStrategy implements OtpStrategy {

    private final String staticCode;
    private final Instant sessionClosesAt;

    public StaticOtpStrategy(String staticCode, Instant sessionClosesAt) {
        Objects.requireNonNull(staticCode, "staticCode is required");
        if (!staticCode.matches("\\d{4,8}")) {
            throw new IllegalArgumentException("staticCode must contain 4 to 8 digits");
        }
        this.staticCode = staticCode;
        this.sessionClosesAt = Objects.requireNonNull(sessionClosesAt, "sessionClosesAt is required");
    }

    @Override
    public String currentCode(Instant at) {
        return staticCode;
    }

    @Override
    public Instant validUntil(Instant at) {
        return sessionClosesAt;
    }

    @Override
    public boolean verify(String candidateCode, Instant at) {
        if (candidateCode == null) {
            return false;
        }
        return ConstantTime.equals(staticCode, candidateCode);
    }

    @Override
    public OtpMode mode() {
        return OtpMode.STATIC;
    }
}
