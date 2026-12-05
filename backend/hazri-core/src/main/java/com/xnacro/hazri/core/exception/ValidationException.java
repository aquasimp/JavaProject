package com.xnacro.hazri.core.exception;

import com.xnacro.hazri.core.model.ReasonCode;

/**
 * Thrown when client-supplied inputs violate domain invariants or bounds.
 */
public class ValidationException extends HazriException {

    public ValidationException(ReasonCode reasonCode, String message) {
        super(reasonCode, message);
    }

    public ValidationException(String message) {
        super(null, message);
    }
}
