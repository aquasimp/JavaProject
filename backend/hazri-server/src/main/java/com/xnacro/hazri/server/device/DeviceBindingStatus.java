package com.xnacro.hazri.server.device;

import com.xnacro.hazri.core.model.DeviceBindingState;

/**
 * Persistence lifecycle status of a {@link DeviceBinding} (§6).
 */
public enum DeviceBindingStatus {
    ACTIVE,
    PENDING,
    REVOKED,
    REJECTED;

    public DeviceBindingState toCoreState() {
        return switch (this) {
            case ACTIVE -> DeviceBindingState.ACTIVE;
            case PENDING -> DeviceBindingState.PENDING;
            case REVOKED, REJECTED -> DeviceBindingState.REVOKED;
        };
    }
}
