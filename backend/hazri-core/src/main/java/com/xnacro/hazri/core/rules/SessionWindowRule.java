package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Layer 1: Verifies that the session is open, within its marking window, and the student is enrolled.
 */
public final class SessionWindowRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "SessionWindowRule";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        SessionConfig session = context.session();
        if (session.isClosed()) {
            return RuleOutcome.hardFail(ReasonCode.SESSION_CLOSED, "Session: closed");
        }
        if (!session.isOpen()) {
            return RuleOutcome.hardFail(ReasonCode.SESSION_NOT_OPEN, "Session: not open");
        }
        if (!context.isStudentEnrolled()) {
            return RuleOutcome.hardFail(ReasonCode.NOT_ENROLLED, "Enrollment: missing");
        }
        if (!session.window().isWithinMarkingWindow(context.evaluatedAt())) {
            return RuleOutcome.hardFail(ReasonCode.SESSION_CLOSED, "Session: outside window");
        }
        return RuleOutcome.pass();
    }
}
