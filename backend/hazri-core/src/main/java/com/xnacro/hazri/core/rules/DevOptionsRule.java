package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.DeviceIntegrityFlags;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 10: Adds soft risk when Developer Options or USB Debugging is enabled on the phone.
 */
public final class DevOptionsRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "DevOptionsRule";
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
        DeviceIntegrityFlags flags = context.integrityFlags();
        if (flags.developerOptions() || flags.usbDebugging()) {
            return RuleOutcome.softFail(10, ReasonCode.DEV_OPTIONS_ON, "Device: developer/USB debug on");
        }
        return RuleOutcome.pass();
    }
}
