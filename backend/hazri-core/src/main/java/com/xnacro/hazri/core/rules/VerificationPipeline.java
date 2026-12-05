package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RiskScore;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.model.VerificationDecision;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Chain-of-Responsibility / Pipeline orchestrator executing all {@link VerificationRule}s
 * polymorphically without any framework or I/O dependencies.
 */
public final class VerificationPipeline {

    private final SessionWindowRule sessionWindowRule = new SessionWindowRule();
    private final List<VerificationRule> rules;
    private final VerificationPolicy policy;

    public VerificationPipeline(VerificationPolicy policy, List<VerificationRule> rules) {
        this.policy = Objects.requireNonNull(policy, "policy is required");
        this.rules = List.copyOf(Objects.requireNonNull(rules, "rules are required"));
    }

    /**
     * Builds the default production pipeline combining all 10 verification layers.
     */
    public static VerificationPipeline defaultPipeline(VerificationPolicy policy) {
        RoomProofRule roomProofRule = new RoomProofRule(List.of(
                new BleRoomProofProvider(),
                new WifiRoomProofProvider()
        ));
        return new VerificationPipeline(policy, List.of(
                new DeviceAndSignatureRule(),
                new ChallengeRule(),
                new BiometricRule(),
                new OtpRule(),
                roomProofRule,
                new LocationSpoofRule(),
                new GpsLocationRule(),
                new DwellTimingRule(),
                new DevOptionsRule(),
                new OsPatchRule(),
                new SharedIpClusterRule(),
                new RecentRejectionsRule()
        ));
    }

    /**
     * Evaluates a single student attendance submission and returns a deterministic decision.
     */
    public VerificationDecision evaluate(VerificationContext context) {
        Objects.requireNonNull(context, "context is required");
        PipelineState state = new PipelineState();

        // Layer 1 gate: ensure session is open, in window, and student is enrolled.
        RuleOutcome windowOutcome = sessionWindowRule.evaluate(context, policy, state);
        if (windowOutcome instanceof RuleOutcome.HardFail hard) {
            return new VerificationDecision(
                    AttendanceStatus.REJECTED,
                    RiskScore.ZERO,
                    List.of(hard.code()),
                    hard.code().getStudentHint(),
                    String.join(" · ", state.evidenceNotes()),
                    hard.code().isRetryable()
            );
        }

        // Idempotency: duplicate submission returns the prior status without creating another row.
        AttendanceStatus existing = context.existingAttendanceStatus();
        if (existing != null && existing != AttendanceStatus.REJECTED) {
            return new VerificationDecision(
                    existing,
                    RiskScore.ZERO,
                    List.of(ReasonCode.ALREADY_MARKED),
                    ReasonCode.ALREADY_MARKED.getStudentHint(),
                    "Already recorded: " + existing,
                    false
            );
        }

        RiskScore score = RiskScore.ZERO;
        List<ReasonCode> hardCodes = new ArrayList<>();
        List<ReasonCode> softCodes = new ArrayList<>();

        for (VerificationRule rule : rules) {
            RuleOutcome outcome = rule.evaluate(context, policy, state);
            if (outcome instanceof RuleOutcome.HardFail hard) {
                hardCodes.add(hard.code());
                if (rule.shortCircuitsOnHardFail()) {
                    return new VerificationDecision(
                            AttendanceStatus.REJECTED,
                            score,
                            List.copyOf(hardCodes),
                            hard.code().getStudentHint(),
                            String.join(" · ", state.evidenceNotes()),
                            hard.code().isRetryable()
                    );
                }
            } else if (outcome instanceof RuleOutcome.SoftFail soft) {
                score = score.plus(soft.points());
                softCodes.add(soft.code());
            }
        }

        String evidenceSummary = String.join(" · ", state.evidenceNotes());
        if (!hardCodes.isEmpty()) {
            ReasonCode primary = hardCodes.get(0);
            boolean retryable = hardCodes.stream().allMatch(ReasonCode::isRetryable);
            return new VerificationDecision(
                    AttendanceStatus.REJECTED,
                    score,
                    List.copyOf(hardCodes),
                    primary.getStudentHint(),
                    evidenceSummary,
                    retryable
            );
        }

        if (score.reaches(policy.rejectThreshold())) {
            List<ReasonCode> codes = new ArrayList<>();
            codes.add(ReasonCode.RISK_TOO_HIGH);
            codes.addAll(softCodes);
            return new VerificationDecision(
                    AttendanceStatus.REJECTED,
                    score,
                    List.copyOf(codes),
                    ReasonCode.RISK_TOO_HIGH.getStudentHint(),
                    evidenceSummary,
                    false
            );
        }

        if (score.reaches(policy.flagThreshold())) {
            return new VerificationDecision(
                    AttendanceStatus.PENDING_REVIEW,
                    score,
                    List.copyOf(softCodes),
                    ReasonCode.NEEDS_REVIEW.getStudentHint(),
                    evidenceSummary,
                    false
            );
        }

        AttendanceStatus status = context.session().window().isLate(context.evaluatedAt())
                ? AttendanceStatus.LATE
                : AttendanceStatus.PRESENT;
        String hint = status == AttendanceStatus.LATE
                ? "Attendance marked as LATE."
                : "Attendance marked successfully.";

        return new VerificationDecision(
                status,
                score,
                List.copyOf(softCodes),
                hint,
                evidenceSummary,
                false
        );
    }
}
