package com.xnacro.hazri.server.session;

import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.otp.OtpMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Attendance session entity encapsulating its own lifecycle transitions via {@link SessionState}.
 * Exposes no public setter for {@code status}.
 */
@Entity
@Table(name = "class_sessions")
public class ClassSession {

    @Id
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "teacher_id", nullable = false)
    private UUID teacherId;

    @Column(name = "room_id")
    private UUID roomId;

    @Column(name = "ad_hoc", nullable = false)
    private boolean adHoc;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SessionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "otp_mode", nullable = false, length = 16)
    private OtpMode otpMode;

    @Column(name = "otp_step_seconds", nullable = false)
    private int otpStepSeconds;

    @Column(name = "secret_enc", nullable = false, columnDefinition = "TEXT")
    private String secretEnc;

    @Column(name = "static_code_hash", length = 128)
    private String staticCodeHash;

    @Column(name = "anchor_lat", nullable = false)
    private double anchorLat;

    @Column(name = "anchor_lng", nullable = false)
    private double anchorLng;

    @Column(name = "anchor_accuracy_m", nullable = false)
    private double anchorAccuracyM;

    @Column(name = "wifi_baseline_json", nullable = false, columnDefinition = "TEXT")
    private String wifiBaselineJson;

    @Column(name = "ble_enabled", nullable = false)
    private boolean bleEnabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "security_level", nullable = false, length = 16)
    private SecurityLevel securityLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "security_mode", nullable = false, length = 16)
    private SecurityMode securityMode;

    @Column(name = "radius_m", nullable = false)
    private double radiusM;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "closes_at", nullable = false)
    private Instant closesAt;

    @Column(name = "late_after", nullable = false)
    private Instant lateAfter;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected ClassSession() {
    }

    public ClassSession(
            UUID id,
            UUID courseId,
            UUID teacherId,
            UUID roomId,
            boolean adHoc,
            SessionStatus status,
            OtpMode otpMode,
            int otpStepSeconds,
            String secretEnc,
            String staticCodeHash,
            double anchorLat,
            double anchorLng,
            double anchorAccuracyM,
            String wifiBaselineJson,
            boolean bleEnabled,
            SecurityLevel securityLevel,
            SecurityMode securityMode,
            double radiusM,
            Instant openedAt,
            Instant closesAt,
            Instant lateAfter
    ) {
        this.id = Objects.requireNonNull(id);
        this.courseId = Objects.requireNonNull(courseId);
        this.teacherId = Objects.requireNonNull(teacherId);
        this.roomId = roomId;
        this.adHoc = adHoc;
        this.status = Objects.requireNonNull(status);
        this.otpMode = Objects.requireNonNull(otpMode);
        this.otpStepSeconds = otpStepSeconds;
        this.secretEnc = Objects.requireNonNull(secretEnc);
        this.staticCodeHash = staticCodeHash;
        this.anchorLat = anchorLat;
        this.anchorLng = anchorLng;
        this.anchorAccuracyM = anchorAccuracyM;
        this.wifiBaselineJson = wifiBaselineJson == null ? "{}" : wifiBaselineJson;
        this.bleEnabled = bleEnabled;
        this.securityLevel = Objects.requireNonNull(securityLevel);
        this.securityMode = Objects.requireNonNull(securityMode);
        this.radiusM = radiusM;
        this.openedAt = Objects.requireNonNull(openedAt);
        this.closesAt = Objects.requireNonNull(closesAt);
        this.lateAfter = Objects.requireNonNull(lateAfter);
    }

    public UUID getId() { return id; }
    public UUID getCourseId() { return courseId; }
    public UUID getTeacherId() { return teacherId; }
    public UUID getRoomId() { return roomId; }
    public boolean isAdHoc() { return adHoc; }
    public SessionStatus getStatus() { return status; }
    public OtpMode getOtpMode() { return otpMode; }
    public int getOtpStepSeconds() { return otpStepSeconds; }
    public String getSecretEnc() { return secretEnc; }
    public String getStaticCodeHash() { return staticCodeHash; }
    public double getAnchorLat() { return anchorLat; }
    public double getAnchorLng() { return anchorLng; }
    public double getAnchorAccuracyM() { return anchorAccuracyM; }
    public String getWifiBaselineJson() { return wifiBaselineJson; }
    public boolean isBleEnabled() { return bleEnabled; }
    public SecurityLevel getSecurityLevel() { return securityLevel; }
    public SecurityMode getSecurityMode() { return securityMode; }
    public double getRadiusM() { return radiusM; }
    public Instant getOpenedAt() { return openedAt; }
    public Instant getClosesAt() { return closesAt; }
    public Instant getLateAfter() { return lateAfter; }
    public Instant getClosedAt() { return closedAt; }

    public void close(Instant now) {
        this.status = SessionState.forStatus(this.status).close(this, now);
        this.closedAt = Objects.requireNonNull(now);
    }

    public void extend(Instant newClosesAt, Instant now) {
        this.status = SessionState.forStatus(this.status).extend(this, newClosesAt, now);
        this.closesAt = Objects.requireNonNull(newClosesAt);
    }

    public void cancel(Instant now) {
        this.status = SessionState.forStatus(this.status).cancel(this, now);
        this.closedAt = Objects.requireNonNull(now);
    }

    public void replaceStaticSecret(String newSecretEnc, String newStaticHash) {
        this.secretEnc = Objects.requireNonNull(newSecretEnc);
        this.staticCodeHash = Objects.requireNonNull(newStaticHash);
    }
}
