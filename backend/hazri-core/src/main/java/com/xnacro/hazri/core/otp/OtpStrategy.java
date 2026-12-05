package com.xnacro.hazri.core.otp;

import java.time.Instant;

/**
 * Strategy interface for classroom OTP generation and verification.
 */
public interface OtpStrategy {

    /**
     * Generates the active OTP code at the given instant.
     */
    String currentCode(Instant at);

    /**
     * Computes when the active code expires (null if static until session closes).
     */
    Instant validUntil(Instant at);

    /**
     * Verifies a submitted OTP in constant time against accepted time steps.
     */
    boolean verify(String candidateCode, Instant at);

    /**
     * Returns the strategy mode represented by this implementation.
     */
    OtpMode mode();
}
