package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 6: Requires per-use strong biometric authentication (or policy-permitted fallback).
 */
public final class BiometricRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "BiometricRule";
    }

    @Override
    protected String passEvidenceNote(VerificationContext context, PipelineState state) {
        return "Biometric: strong";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        if (context.isStrongBiometricUsed()) {
            return RuleOutcome.pass();
        }
        if (context.isCredentialFallbackUsed() && policy.allowCredentialFallback()) {
            return RuleOutcome.softFail(25, ReasonCode.DEVICE_CREDENTIAL_USED, "Biometric: device credential fallback");
        }
        return RuleOutcome.hardFail(ReasonCode.BIOMETRIC_REQUIRED, "Biometric: not confirmed");
    }
}
