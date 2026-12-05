package com.xnacro.hazri.core.model;

/**
 * Operating security mode of the Hazri server.
 * DEMO allows emulator-friendly testing with elevated risk scoring; STRICT enforces hardware security.
 */
public enum SecurityMode {
    DEMO,
    STRICT
}
