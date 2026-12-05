package com.xnacro.hazri.core.exception;

import com.xnacro.hazri.core.model.ReasonCode;

/**
 * Thrown when an authenticated user attempts an action outside their role or resource ownership.
 */
public class AuthorizationException extends HazriException {

    public AuthorizationException(ReasonCode reasonCode, String message) {
        super(reasonCode, message);
    }

    public AuthorizationException(String message) {
        super(null, message);
    }
}
