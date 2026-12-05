package com.xnacro.hazri.core.geo;

import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.Result;
import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class GeoMathTest {

    @Test
    void haversineMatchesKnownCityPairDistance() {
        // New Delhi (28.6139, 77.2090) to Mumbai (19.0760, 72.8777) ~ 1,148 km
        GeoPoint delhi = new GeoPoint(28.6139, 77.2090);
        GeoPoint mumbai = new GeoPoint(19.0760, 72.8777);

        double meters = GeoMath.haversineMeters(delhi, mumbai);
        assertThat(meters).isCloseTo(1_148_000.0, within(10_000.0));
    }

    @Test
    void haversineZeroForIdenticalPoints() {
        GeoPoint p = new GeoPoint(24.9200, 86.2200);
        assertThat(GeoMath.haversineMeters(p, p)).isEqualTo(0.0);
    }

    @Test
    void geoPointValidatesBounds() {
        assertThatThrownBy(() -> new GeoPoint(91.0, 0.0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GeoPoint(0.0, -181.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void medianHandlesOddAndEvenLists() {
        assertThat(GeoMath.median(java.util.List.of(30.0, 10.0, 20.0))).isEqualTo(20.0);
        assertThat(GeoMath.median(java.util.List.of(40.0, 10.0, 30.0, 20.0))).isEqualTo(25.0);
    }

    @Test
    void roomAnchorValidatorRejectsTeacherOutsideRoomAndAcceptsInside() {
        VerificationPolicy policy = VerificationPolicy.defaults();
        GeoPoint room = new GeoPoint(24.9200, 86.2200);
        GeoPoint outside = new GeoPoint(24.9230, 86.2200);

        Result<GeoPoint> rejected = RoomAnchorValidator.validateTeacherInRoom(outside, 10.0, room, 50.0, policy);
        assertThat(rejected.isFailure()).isTrue();
        assertThat(rejected.errorCode()).contains(ReasonCode.TEACHER_NOT_AT_ROOM);

        Result<GeoPoint> accepted = RoomAnchorValidator.validateTeacherInRoom(room, 10.0, room, 50.0, policy);
        assertThat(accepted.isSuccess()).isTrue();

        Result<GeoPoint> weakAccuracy = RoomAnchorValidator.validateAdHocAnchor(room, 80.0, policy);
        assertThat(weakAccuracy.isFailure()).isTrue();
        assertThat(weakAccuracy.errorCode()).contains(ReasonCode.LOCATION_INSUFFICIENT);

        Result<GeoPoint> validAdHoc = RoomAnchorValidator.validateAdHocAnchor(room, 20.0, policy);
        assertThat(validAdHoc.isSuccess()).isTrue();
    }

    @Test
    void sessionSecurityMeterClassifiesHighMediumLow() {
        VerificationPolicy policy = VerificationPolicy.defaults();

        var high = SessionSecurityEvaluator.evaluate(true, 0, false, 20.0, OtpMode.ROTATING, policy);
        assertThat(high.level()).isEqualTo(SecurityLevel.HIGH);

        var medium = SessionSecurityEvaluator.evaluate(false, 1, true, 15.0, OtpMode.ROTATING, policy);
        assertThat(medium.level()).isEqualTo(SecurityLevel.MEDIUM);

        var lowStatic = SessionSecurityEvaluator.evaluate(false, 0, true, 15.0, OtpMode.STATIC, policy);
        assertThat(lowStatic.level()).isEqualTo(SecurityLevel.LOW);

        var lowWeak = SessionSecurityEvaluator.evaluate(false, 0, false, 45.0, OtpMode.ROTATING, policy);
        assertThat(lowWeak.level()).isEqualTo(SecurityLevel.LOW);
    }
}
