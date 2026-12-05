package com.xnacro.hazri.core.geo;

import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.Result;
import com.xnacro.hazri.core.rules.VerificationPolicy;

/**
 * Validates that a teacher starting a session is physically inside the chosen room's geofence
 * and has acceptable GPS accuracy for ad-hoc session anchors.
 */
public final class RoomAnchorValidator {

    private RoomAnchorValidator() {
    }

    /**
     * Validates a teacher's anchor location against a calibrated room boundary.
     */
    public static Result<GeoPoint> validateTeacherInRoom(
            GeoPoint teacherPoint,
            double teacherAccuracyM,
            GeoPoint roomCenter,
            double roomRadiusM,
            VerificationPolicy policy
    ) {
        if (teacherAccuracyM < 0 || teacherAccuracyM > policy.anchorMaxAccuracyM()) {
            return Result.fail(ReasonCode.LOCATION_INSUFFICIENT,
                    "Location accuracy is too weak. Move near a window and try again.");
        }
        double distance = GeoMath.haversineMeters(teacherPoint, roomCenter);
        double adjusted = Math.max(0.0, distance - Math.min(teacherAccuracyM, policy.accuracyCapM()));
        if (adjusted > roomRadiusM) {
            return Result.fail(ReasonCode.TEACHER_NOT_AT_ROOM, ReasonCode.TEACHER_NOT_AT_ROOM.getStudentHint());
        }
        return Result.ok(teacherPoint);
    }

    /**
     * Validates an ad-hoc session anchor captured from the teacher's device when no Room is chosen.
     */
    public static Result<GeoPoint> validateAdHocAnchor(
            GeoPoint teacherPoint,
            double teacherAccuracyM,
            VerificationPolicy policy
    ) {
        if (teacherAccuracyM < 0 || teacherAccuracyM > policy.anchorMaxAccuracyM()) {
            return Result.fail(ReasonCode.LOCATION_INSUFFICIENT,
                    "Anchor accuracy exceeds threshold; step closer to a window and retry.");
        }
        return Result.ok(teacherPoint);
    }
}
