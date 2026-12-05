package com.xnacro.hazri.core.exception;

/**
 * Checked exception representing recoverable parsing or cryptographic format failures.
 */
public class HazriCheckedException extends Exception {

    public HazriCheckedException(String message) {
        super(message);
    }

    public HazriCheckedException(String message, Throwable cause) {
        super(message, cause);
    }
}
