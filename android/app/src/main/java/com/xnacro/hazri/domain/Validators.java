package com.xnacro.hazri.domain;

import java.util.Locale;

/**
 * Pure Java input validation helpers shared across auth, student, and teacher forms.
 */
public final class Validators {

    private Validators() {
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= 10 && password.length() <= 128;
    }

    public static boolean isValidOtp(String otp) {
        if (otp == null || otp.length() != 6) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            if (!Character.isDigit(otp.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }
        String t = email.trim();
        int at = t.indexOf('@');
        int dot = t.lastIndexOf('.');
        return at > 0 && dot > at + 1 && dot < t.length() - 1;
    }

    public static boolean isValidRollNo(String rollNo) {
        if (rollNo == null) {
            return false;
        }
        String t = rollNo.trim().toUpperCase(Locale.ROOT);
        return !t.isEmpty() && t.length() <= 40;
    }
}
