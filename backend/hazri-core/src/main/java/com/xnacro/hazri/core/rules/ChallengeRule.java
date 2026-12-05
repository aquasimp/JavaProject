package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.crypto.ConstantTime;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 3: Enforces single-use, time-bounded server challenges bound to student + session.
 */
public final class ChallengeRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "ChallengeRule";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        if (!context.isChallengeFound() || !context.isChallengeMatchesBinding()) {
            return RuleOutcome.hardFail(ReasonCode.CHALLENGE_INVALID, "Challenge: invalid");
        }
        if (context.isChallengeConsumed()) {
            return RuleOutcome.hardFail(ReasonCode.CHALLENGE_REUSED, "Challenge: reused");
        }
        if (context.expectedNonce() == null
                || context.submittedNonce() == null
                || !ConstantTime.equals(context.expectedNonce(), context.submittedNonce())) {
            return RuleOutcome.hardFail(ReasonCode.CHALLENGE_INVALID, "Challenge: nonce mismatch");
        }
        if (context.challengeExpiresAt() == null
                || context.evaluatedAt().isAfter(context.challengeExpiresAt())) {
            return RuleOutcome.hardFail(ReasonCode.CHALLENGE_EXPIRED, "Challenge: expired");
        }
        return RuleOutcome.pass();
    }
}
