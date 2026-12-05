package com.xnacro.hazri.domain;

import androidx.annotation.StringRes;

import com.xnacro.hazri.R;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Maps server {@code ReasonCode} tokens to localized student-friendly resource strings (§10.6).
 * Never surfaces raw enum codes to end users.
 */
public final class ReasonCodeMapper {

    private static final Map<String, Integer> MAP;

    static {
        Map<String, Integer> m = new HashMap<>();
        m.put("SESSION_NOT_OPEN", R.string.rc_session_not_open);
        m.put("SESSION_CLOSED", R.string.rc_session_not_open);
        m.put("NOT_ENROLLED", R.string.rc_not_enrolled);
        m.put("OTP_INVALID", R.string.rc_otp_invalid);
        m.put("OTP_LOCKED", R.string.rc_otp_locked);
        m.put("OTP_MULTIPLE_FAILURES", R.string.rc_otp_invalid);
        m.put("CHALLENGE_INVALID", R.string.rc_challenge_invalid);
        m.put("CHALLENGE_REUSED", R.string.rc_challenge_invalid);
        m.put("CHALLENGE_EXPIRED", R.string.rc_challenge_expired);
        m.put("SIGNATURE_INVALID", R.string.rc_signature_invalid);
        m.put("DEVICE_NOT_BOUND", R.string.rc_device_not_bound);
        m.put("DEVICE_PENDING_APPROVAL", R.string.rc_device_not_bound);
        m.put("DEVICE_REVOKED", R.string.rc_device_not_bound);
        m.put("ATTESTATION_FAILED", R.string.rc_attestation_failed);
        m.put("BIOMETRIC_REQUIRED", R.string.rc_biometric_required);
        m.put("DEVICE_CREDENTIAL_USED", R.string.rc_biometric_required);
        m.put("MOCK_LOCATION", R.string.rc_mock_location);
        m.put("LOCATION_INSUFFICIENT", R.string.rc_location_insufficient);
        m.put("LOCATION_OUTSIDE", R.string.rc_location_outside);
        m.put("LOCATION_UNCERTAIN", R.string.rc_location_uncertain);
        m.put("LOCATION_IMPLAUSIBLE", R.string.rc_location_uncertain);
        m.put("ROOM_PROOF_FAILED", R.string.rc_room_proof);
        m.put("ROOM_PROOF_UNAVAILABLE", R.string.rc_room_proof);
        m.put("ROOM_PROOF_WEAK", R.string.rc_room_proof);
        m.put("TIMING_SUSPICIOUS", R.string.rc_timing_suspicious);
        m.put("SHARED_IP_CLUSTER", R.string.rc_needs_review);
        m.put("DEV_OPTIONS_ON", R.string.rc_needs_review);
        m.put("OLD_OS_PATCH", R.string.rc_needs_review);
        m.put("RECENT_REJECTIONS", R.string.rc_needs_review);
        m.put("RISK_TOO_HIGH", R.string.rc_risk_too_high);
        m.put("NEEDS_REVIEW", R.string.rc_needs_review);
        m.put("RATE_LIMITED", R.string.rc_rate_limited);
        m.put("ALREADY_MARKED", R.string.rc_already_marked);
        m.put("TEACHER_NOT_AT_ROOM", R.string.rc_teacher_not_at_room);
        MAP = Collections.unmodifiableMap(m);
    }

    private ReasonCodeMapper() {
    }

    @StringRes
    public static int stringResFor(String code) {
        if (code == null) {
            return R.string.rc_generic;
        }
        Integer res = MAP.get(code.trim());
        return res != null ? res : R.string.rc_generic;
    }

    public static Map<String, Integer> allMappings() {
        return MAP;
    }
}
