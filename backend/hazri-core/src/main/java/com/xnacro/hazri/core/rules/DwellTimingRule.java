package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

import java.time.Duration;

/**
 * Layer 10: Flags impossibly fast submissions faster than {@code minDwellMillis} after challenge issuance.
 */
public final class DwellTimingRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "DwellTimingRule";
    }

    @Override
    public boolean shortCircuitsOnHardFail() {
        return false;
    }

    @Override
    protected boolean isApplicable(VerificationContext context, VerificationPolicy policy) {
        return context.challengeIssuedAt() != null;
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        long elapsedMs = Duration.between(context.challengeIssuedAt(), context.evaluatedAt()).toMillis();
        if (elapsedMs < policy.minDwellMillis()) {
            return RuleOutcome.softFail(20, ReasonCode.TIMING_SUSPICIOUS,
                    "Timing: submitted in " + elapsedMs + " ms");
        }
        return RuleOutcome.pass();
    }
}
