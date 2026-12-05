package com.xnacro.hazri.core.model;

import java.util.Objects;

/**
 * Sealed hierarchy representing the outcome of evaluating a single {@code VerificationRule}.
 */
public sealed interface RuleOutcome permits RuleOutcome.Pass, RuleOutcome.SoftFail, RuleOutcome.HardFail {

    static Pass pass() {
        return Pass.INSTANCE;
    }

    static SoftFail softFail(int points, ReasonCode code, String evidenceNote) {
        return new SoftFail(points, code, evidenceNote);
    }

    static HardFail hardFail(ReasonCode code, String evidenceNote) {
        return new HardFail(code, evidenceNote);
    }

    /** Rule passed with zero added risk. */
    record Pass() implements RuleOutcome {
        private static final Pass INSTANCE = new Pass();
    }

    /** Soft anomaly that adds risk points and contributes to evidence summaries. */
    record SoftFail(int points, ReasonCode code, String evidenceNote) implements RuleOutcome {
        public SoftFail {
            if (points < 0) {
                throw new IllegalArgumentException("SoftFail points cannot be negative");
            }
            Objects.requireNonNull(code, "ReasonCode is required");
            evidenceNote = evidenceNote == null ? "" : evidenceNote;
        }
    }

    /** Hard failure that stops acceptance immediately regardless of total risk score. */
    record HardFail(ReasonCode code, String evidenceNote) implements RuleOutcome {
        public HardFail {
            Objects.requireNonNull(code, "ReasonCode is required");
            evidenceNote = evidenceNote == null ? "" : evidenceNote;
        }
    }
}
