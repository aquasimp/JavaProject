package com.xnacro.hazri.core.model;

import java.util.List;
import java.util.Objects;

/**
 * Immutable decision emitted by {@code VerificationPipeline} for a student attendance submission.
 * Never reveals raw coordinates, radii, or hidden thresholds to students.
 */
public record VerificationDecision(
        AttendanceStatus status,
        RiskScore riskScore,
        List<ReasonCode> reasonCodes,
        String hint,
        String evidenceSummary,
        boolean retryable
) {
    public VerificationDecision {
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(riskScore, "riskScore is required");
        reasonCodes = reasonCodes == null ? List.of() : List.copyOf(reasonCodes);
        hint = hint == null ? "" : hint;
        evidenceSummary = evidenceSummary == null ? "" : evidenceSummary;
    }
}
