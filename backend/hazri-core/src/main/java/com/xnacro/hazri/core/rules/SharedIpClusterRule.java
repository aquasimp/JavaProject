package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 10: Flags network collusion clusters where many distinct students submit from one IP within 60 s.
 */
public final class SharedIpClusterRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "SharedIpClusterRule";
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
        if (context.sharedIpDistinctStudentsLast60s() >= policy.sharedIpClusterThreshold()) {
            return RuleOutcome.softFail(15, ReasonCode.SHARED_IP_CLUSTER,
                    "Network: shared IP cluster (" + context.sharedIpDistinctStudentsLast60s() + " students)");
        }
        return RuleOutcome.pass();
    }
}
