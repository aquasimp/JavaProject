package com.xnacro.hazri.data.remote.dto;

import java.util.List;

/**
 * Session lifecycle, signed attendance envelope, live secrets, live monitor, and analytics DTOs.
 */
public final class AttendanceSessionDtos {

    private AttendanceSessionDtos() {
    }

    public static class AnchorFix {
        public final double lat;
        public final double lng;
        public final double accuracyM;

        public AnchorFix(double lat, double lng, double accuracyM) {
            this.lat = lat;
            this.lng = lng;
            this.accuracyM = accuracyM;
        }
    }

    public static class OpenSessionRequest {
        public final String courseId;
        public final String roomId;
        public final String otpMode;
        public final Integer otpStepSeconds;
        public final Integer markingWindowMinutes;
        public final Integer lateAfterMinutes;
        public final Double radiusM;
        public final boolean bleAdvertiseSupported;
        public final List<AnchorFix> anchorFixes;
        public final List<CourseRoomDtos.RawWifiScan> wifiScans;

        public OpenSessionRequest(
                String courseId,
                String roomId,
                String otpMode,
                Integer otpStepSeconds,
                Integer markingWindowMinutes,
                Integer lateAfterMinutes,
                Double radiusM,
                boolean bleAdvertiseSupported,
                List<AnchorFix> anchorFixes,
                List<CourseRoomDtos.RawWifiScan> wifiScans
        ) {
            this.courseId = courseId;
            this.roomId = roomId;
            this.otpMode = otpMode;
            this.otpStepSeconds = otpStepSeconds;
            this.markingWindowMinutes = markingWindowMinutes;
            this.lateAfterMinutes = lateAfterMinutes;
            this.radiusM = radiusM;
            this.bleAdvertiseSupported = bleAdvertiseSupported;
            this.anchorFixes = anchorFixes;
            this.wifiScans = wifiScans;
        }
    }

    public static class ExtendSessionRequest {
        public final int extraMinutes;

        public ExtendSessionRequest(int extraMinutes) {
            this.extraMinutes = extraMinutes;
        }
    }

    public static class TeacherSessionResponse {
        public String id;
        public String courseId;
        public String roomId;
        public boolean adHoc;
        public String status;
        public String otpMode;
        public int otpStepSeconds;
        public boolean bleEnabled;
        public String securityLevel;
        public String securityMode;
        public List<String> securityReasons;
        public double radiusM;
        public String openedAt;
        public String lateAfter;
        public String closesAt;
        public String closedAt;
    }

    public static class ActiveStudentSessionResponse {
        public String id;
        public String courseId;
        public String courseCode;
        public String courseName;
        public String otpMode;
        public boolean bleRequired;
        public String securityLevel;
        public String openedAt;
        public String lateAfter;
        public String closesAt;
    }

    public static class ChallengeRequirements {
        public boolean ble;
        public boolean wifi;
        public boolean biometric;
    }

    public static class AttendanceChallengeResponse {
        public String challengeId;
        public String nonce;
        public String expiresAt;
        public ChallengeRequirements requires;
    }

    public static class SignedEnvelopeRequest {
        public final String payload;
        public final String signature;

        public SignedEnvelopeRequest(String payload, String signature) {
            this.payload = payload;
            this.signature = signature;
        }
    }

    public static class SignedAttendancePayload {
        public int v;
        public String sessionId;
        public String studentId;
        public String challengeId;
        public String nonce;
        public String otp;
        public LocationPayload location;
        public WifiPayload wifi;
        public BlePayload ble;
        public DevicePayload device;
    }

    public static class LocationPayload {
        public List<LocationSampleDto> samples;
    }

    public static class LocationSampleDto {
        public double lat;
        public double lng;
        public double accuracyM;
        public long ageMs;
        public boolean isMock;
        public String provider;
        public long elapsedRealtimeNanos;
    }

    public static class WifiPayload {
        public List<WifiScanDto> scans;
    }

    public static class WifiScanDto {
        public String bssid;
        public int rssiDbm;
        public long ageMs;
    }

    public static class BlePayload {
        public String scanStatus;
        public List<BleHitDto> hits;
    }

    public static class BleHitDto {
        public String token;
        public int rssi;
        public long ageMs;
    }

    public static class DevicePayload {
        public String appVersion;
        public int sdkInt;
        public IntegrityFlagsDto flags;
    }

    public static class IntegrityFlagsDto {
        public boolean debuggable;
        public boolean emulator;
        public boolean rootSuspected;
        public boolean developerOptions;
        public boolean usbDebugging;
        public boolean mockProviderApps;
    }

    public static class MarkAttendanceResponse {
        public String outcome;
        public List<String> reasonCodes;
        public String hint;
        public boolean retryable;
    }

    public static class LiveSecretsResponse {
        public String serverTime;
        public String otpMode;
        public String currentOtp;
        public String otpValidUntil;
        public int otpStepSeconds;
        public boolean bleEnabled;
        public String currentBleToken;
        public String nextBleToken;
        public String bleValidUntil;
    }

    public static class LiveMonitorCounts {
        public int present;
        public int late;
        public int pendingReview;
        public int notMarkedYet;
        public int absentOrRejected;
        public int excused;
        public int otpLocked;
    }

    public static class LiveStudentRow {
        public String studentId;
        public String rollNo;
        public String fullName;
        public String status;
        public String source;
        public Integer riskScore;
        public String evidenceSummary;
        public List<String> reasonCodes;
        public String markedAt;
        public String decisionNote;
        public boolean otpLocked;
    }

    public static class LiveMonitorResponse {
        public TeacherSessionResponse session;
        public LiveMonitorCounts counts;
        public List<LiveStudentRow> roster;
        public List<LiveStudentRow> flaggedQueue;
    }

    public static class ReviewRequest {
        public final boolean approve;
        public final String finalStatus;
        public final String note;

        public ReviewRequest(boolean approve, String finalStatus, String note) {
            this.approve = approve;
            this.finalStatus = finalStatus;
            this.note = note;
        }
    }

    public static class OverrideRequest {
        public final String status;
        public final String reason;

        public OverrideRequest(String status, String reason) {
            this.status = status;
            this.reason = reason;
        }
    }

    public static class StudentCourseSummary {
        public String courseId;
        public String courseCode;
        public String courseName;
        public int heldSessions;
        public int attendedSessions;
        public int presentCount;
        public int lateCount;
        public int excusedCount;
        public int pendingReviewCount;
        public double percentage;
        public boolean belowThreshold;
        public int thresholdPercent;
    }

    public static class StudentHistoryItem {
        public String sessionId;
        public String courseId;
        public String courseCode;
        public String courseName;
        public String openedAt;
        public String status;
        public String source;
        public String markedAt;
        public String decisionNote;
    }

    public static class StudentReportResponse {
        public List<StudentCourseSummary> courses;
        public List<StudentHistoryItem> history;
    }

    public static class BunkCalculatorResponse {
        public String courseId;
        public String courseCode;
        public String courseName;
        public int heldSessions;
        public int attendedSessions;
        public int thresholdPercent;
        public double percentage;
        public boolean safe;
        public boolean recoverable;
        public int classesCanMiss;
        public int classesMustAttend;
    }

    public static class CourseStudentStat {
        public String studentId;
        public String rollNo;
        public String fullName;
        public int heldSessions;
        public int attendedSessions;
        public int presentCount;
        public int lateCount;
        public int excusedCount;
        public int absentCount;
        public int pendingReviewCount;
        public double percentage;
        public boolean defaulter;
    }

    public static class SessionTrendPoint {
        public String sessionId;
        public String openedAt;
        public int presentCount;
        public int lateCount;
        public int pendingReviewCount;
        public int totalEnrolled;
        public double attendancePercentage;
    }

    public static class CourseSummaryResponse {
        public String courseId;
        public String courseCode;
        public String courseName;
        public int thresholdPercent;
        public int totalClosedSessions;
        public List<CourseStudentStat> students;
        public List<SessionTrendPoint> trend;
    }
}
