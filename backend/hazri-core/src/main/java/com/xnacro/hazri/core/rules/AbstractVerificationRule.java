package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Template Method base class for verification rules: validates applicability and records
 * structured evidence notes after executing {@link #doEvaluate}.
 */
public abstract class AbstractVerificationRule implements VerificationRule {

    @Override
    public final RuleOutcome evaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        if (!isApplicable(context, policy)) {
            return RuleOutcome.pass();
        }
        RuleOutcome outcome = doEvaluate(context, policy, state);
        switch (outcome) {
            case RuleOutcome.Pass ignored -> {
                String passNote = passEvidenceNote(context, state);
                if (passNote != null && !passNote.isBlank()) {
                    state.addEvidence(passNote);
                }
            }
            case RuleOutcome.SoftFail soft -> state.addEvidence(soft.evidenceNote());
            case RuleOutcome.HardFail hard -> state.addEvidence(hard.evidenceNote());
        }
        return outcome;
    }

    protected boolean isApplicable(VerificationContext context, VerificationPolicy policy) {
        return true;
    }

    protected String passEvidenceNote(VerificationContext context, PipelineState state) {
        return null;
    }

    protected abstract RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    );
}
