package com.xnacro.hazri.core.exception;

import com.xnacro.hazri.core.model.ReasonCode;

/**
 * Base runtime exception for domain and business-rule failures in Hazri.
 * All module-specific unchecked exceptions inherit from this class so callers
 * and REST exception handlers can handle them uniformly.
 */
public class HazriException extends RuntimeException {

    private final ReasonCode reasonCode;

    public HazriException(ReasonCode reasonCode, String message) {
        super(message);
        this.reasonCode = reasonCode;
    }

    public HazriException(ReasonCode reasonCode, String message, Throwable cause) {
        super(message, cause);
        this.reasonCode = reasonCode;
    }

    public ReasonCode getReasonCode() {
        return reasonCode;
    }
}
