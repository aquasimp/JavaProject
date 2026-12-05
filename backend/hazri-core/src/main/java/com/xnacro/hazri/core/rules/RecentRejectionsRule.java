package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 10: Applies incremental risk (+10 per recent rejection, max 3) to slow down trial-and-error probing.
 */
public final class RecentRejectionsRule extends AbstractVerificationRule {

    private static final int MAX_COUNTED_REJECTIONS = 3;

    @Override
    public String ruleName() {
        return "RecentRejectionsRule";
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
        int counted = Math.min(MAX_COUNTED_REJECTIONS, Math.max(0, context.recentRejectionsInSession()));
        if (counted > 0) {
            return RuleOutcome.softFail(counted * 10, ReasonCode.RECENT_REJECTIONS,
                    "History: " + counted + " recent rejections");
        }
        return RuleOutcome.pass();
    }
}
