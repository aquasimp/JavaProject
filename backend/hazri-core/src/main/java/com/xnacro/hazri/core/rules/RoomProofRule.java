package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.RoomProofResult;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Layer 9: Evaluates enabled {@link RoomProofProvider}s (BLE and/or Wi-Fi) and combines
 * their scores per §5.4 (any PASS yields 0 points; otherwise highest failure risk applies).
 */
public final class RoomProofRule extends AbstractVerificationRule {

    private final List<RoomProofProvider> providers;

    public RoomProofRule(List<RoomProofProvider> providers) {
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers are required"));
    }

    @Override
    public String ruleName() {
        return "RoomProofRule";
    }

    @Override
    public boolean shortCircuitsOnHardFail() {
        return false;
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        List<RoomProofResult> activeResults = new ArrayList<>();
        for (RoomProofProvider provider : providers) {
            RoomProofResult result = provider.evaluateIfEnabled(context, policy);
            if (result.status() != RoomProofResult.Status.NOT_APPLICABLE) {
                activeResults.add(result);
            }
        }

        if (activeResults.isEmpty()) {
            state.setRoomProofEnabled(false);
            state.addEvidence("Room proof: n/a");
            return RuleOutcome.pass();
        }

        state.setRoomProofEnabled(true);
        List<String> notes = activeResults.stream()
                .map(RoomProofResult::evidenceNote)
                .filter(note -> note != null && !note.isBlank())
                .toList();

        boolean anyPassed = activeResults.stream()
                .anyMatch(r -> r.status() == RoomProofResult.Status.PASS);
        if (anyPassed) {
            state.setRoomProofPassed(true);
            state.addEvidence(String.join(" · ", notes));
            return RuleOutcome.pass();
        }

        RoomProofResult worst = activeResults.stream()
                .max(Comparator.comparingInt(RoomProofResult::riskPoints))
                .orElseThrow();
        return RuleOutcome.softFail(worst.riskPoints(), worst.reasonCode(), String.join(" · ", notes));
    }
}
