package com.xnacro.hazri.core.exception;

import com.xnacro.hazri.core.model.ReasonCode;

/**
 * Thrown on state transitions or uniqueness conflicts (e.g., closing an already closed session).
 */
public class ConflictException extends HazriException {

    public ConflictException(ReasonCode reasonCode, String message) {
        super(reasonCode, message);
    }

    public ConflictException(String message) {
        super(null, message);
    }
}
