package com.xnacro.hazri.core.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Constant-time comparison helpers for secrets, OTP codes, and tokens.
 */
public final class ConstantTime {

    private ConstantTime() {
    }

    /**
     * Compares two strings in constant time with respect to character contents.
     */
    public static boolean equals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = actual.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    /**
     * Compares two byte arrays in constant time.
     */
    public static boolean equals(byte[] expected, byte[] actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected, actual);
    }
}
