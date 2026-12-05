package com.xnacro.hazri;

import com.xnacro.hazri.domain.ReasonCodeMapper;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ensures every documented {@code ReasonCode} maps to a friendly string resource rather than falling back.
 */
public class ReasonCodeMapperTest {

    @Test
    public void mapsKnownReasonCodesAndFallsBackForUnknown() {
        String[] codes = {
                "SESSION_NOT_OPEN", "NOT_ENROLLED", "OTP_INVALID", "OTP_LOCKED",
                "CHALLENGE_EXPIRED", "SIGNATURE_INVALID", "DEVICE_NOT_BOUND",
                "ATTESTATION_FAILED", "BIOMETRIC_REQUIRED", "MOCK_LOCATION",
                "LOCATION_INSUFFICIENT", "LOCATION_OUTSIDE", "LOCATION_UNCERTAIN",
                "ROOM_PROOF_FAILED", "TIMING_SUSPICIOUS", "RISK_TOO_HIGH",
                "NEEDS_REVIEW", "RATE_LIMITED", "ALREADY_MARKED", "TEACHER_NOT_AT_ROOM"
        };
        for (String code : codes) {
            assertThat(ReasonCodeMapper.stringResFor(code))
                    .describedAs("ReasonCode %s", code)
                    .isNotEqualTo(R.string.rc_generic);
        }

        assertThat(ReasonCodeMapper.stringResFor(null)).isEqualTo(R.string.rc_generic);
        assertThat(ReasonCodeMapper.stringResFor("SOMETHING_NEW")).isEqualTo(R.string.rc_generic);
    }
}
