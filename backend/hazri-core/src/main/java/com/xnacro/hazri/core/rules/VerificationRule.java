package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Polymorphic contract for every anti-proxy verification step in {@link VerificationPipeline}.
 */
public interface VerificationRule {

    String ruleName();

    /**
     * When true, a {@link RuleOutcome.HardFail} aborts downstream rules immediately
     * (used for authorization, signature, challenge, and OTP gate checks).
     */
    default boolean shortCircuitsOnHardFail() {
        return true;
    }

    RuleOutcome evaluate(VerificationContext context, VerificationPolicy policy, PipelineState state);
}
