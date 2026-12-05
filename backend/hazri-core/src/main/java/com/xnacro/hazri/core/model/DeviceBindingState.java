package com.xnacro.hazri.core.model;

/**
 * Lifecycle state of a student's bound device key evaluated by the pipeline.
 */
public enum DeviceBindingState {
    ACTIVE,
    PENDING,
    REVOKED,
    NONE
}
