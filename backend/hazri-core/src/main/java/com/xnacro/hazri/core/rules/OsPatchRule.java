package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 10: Adds soft risk when the phone's OS security patch exceeds the configured age threshold.
 */
public final class OsPatchRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "OsPatchRule";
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
        if (context.isOsPatchExpired()) {
            return RuleOutcome.softFail(10, ReasonCode.OLD_OS_PATCH, "Device: outdated OS patch");
        }
        return RuleOutcome.pass();
    }
}
