package com.xnacro.hazri.core.exception;

import com.xnacro.hazri.core.model.ReasonCode;

/**
 * Thrown when cryptographic, OTP, device, or attendance verification fails outside normal pipeline outcomes.
 */
public class VerificationException extends HazriException {

    public VerificationException(ReasonCode reasonCode, String message) {
        super(reasonCode, message);
    }

    public VerificationException(ReasonCode reasonCode, String message, Throwable cause) {
        super(reasonCode, message, cause);
    }
}
