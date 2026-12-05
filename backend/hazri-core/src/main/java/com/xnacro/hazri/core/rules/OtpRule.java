package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.otp.OtpStrategy;
import com.xnacro.hazri.core.otp.OtpStrategyFactory;

/**
 * Layer 2: Verifies rotating or static classroom OTP and enforces wrong-attempt lockout.
 */
public final class OtpRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "OtpRule";
    }

    @Override
    protected String passEvidenceNote(VerificationContext context, PipelineState state) {
        return "OTP: valid";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        if (context.priorWrongOtpAttempts() >= policy.maxWrongOtpAttempts()) {
            return RuleOutcome.hardFail(ReasonCode.OTP_LOCKED, "OTP: locked");
        }

        OtpStrategy strategy = OtpStrategyFactory.create(context.session(), policy.otpDigits());
        if (!strategy.verify(context.submittedOtp(), context.evaluatedAt())) {
            return RuleOutcome.hardFail(ReasonCode.OTP_INVALID, "OTP: invalid");
        }

        if (context.priorWrongOtpAttempts() >= 3) {
            return RuleOutcome.softFail(10, ReasonCode.OTP_MULTIPLE_FAILURES,
                    "OTP: valid after " + context.priorWrongOtpAttempts() + " failures");
        }
        return RuleOutcome.pass();
    }
}
