package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.crypto.SignatureVerifier;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 4 & 5: Verifies active device binding, JWT key binding, and ECDSA-SHA256 signature over exact bytes.
 */
public final class DeviceAndSignatureRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "DeviceAndSignatureRule";
    }

    @Override
    protected String passEvidenceNote(VerificationContext context, PipelineState state) {
        return "Device: bound & signed";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        switch (context.deviceBindingState()) {
            case PENDING -> {
                return RuleOutcome.hardFail(ReasonCode.DEVICE_PENDING_APPROVAL, "Device: pending approval");
            }
            case REVOKED -> {
                return RuleOutcome.hardFail(ReasonCode.DEVICE_REVOKED, "Device: revoked");
            }
            case NONE -> {
                return RuleOutcome.hardFail(ReasonCode.DEVICE_NOT_BOUND, "Device: not bound");
            }
            case ACTIVE -> {
                // Continue verification below.
            }
        }

        if (!context.isDeviceKeyMatchesToken()) {
            return RuleOutcome.hardFail(ReasonCode.DEVICE_NOT_BOUND, "Device: token bound to another device");
        }

        boolean signatureValid = SignatureVerifier.verifyEcdsaSha256(
                context.boundPublicKeyDer(),
                context.signedPayloadBytes(),
                context.signatureDerBytes()
        );
        if (!signatureValid) {
            return RuleOutcome.hardFail(ReasonCode.SIGNATURE_INVALID, "Signature: invalid");
        }
        return RuleOutcome.pass();
    }
}
