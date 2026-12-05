package com.xnacro.hazri.core.model;

/**
 * Advisory client integrity flags gathered by the Android app and signed inside the envelope.
 * Never trusted on their own; used by server rules as risk signals.
 */
public record DeviceIntegrityFlags(
        boolean debuggable,
        boolean emulator,
        boolean rootSuspected,
        boolean developerOptions,
        boolean usbDebugging,
        boolean mockProviderApps
) {
    public static DeviceIntegrityFlags clean() {
        return new DeviceIntegrityFlags(false, false, false, false, false, false);
    }
}
