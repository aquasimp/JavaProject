package com.xnacro.hazri.core;

/**
 * Provides basic module metadata for the zero-dependency Hazri verification core.
 */
public final class HazriCoreInfo {

    private HazriCoreInfo() {
    }

    /**
     * Returns the core engine identifier used for diagnostics and simulation headers.
     */
    public static String engineName() {
        return "hazri-core/1.0";
    }
}
