package com.xnacro.hazri.core.model;

import com.xnacro.hazri.core.otp.OtpMode;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable session parameters required by the verification core.
 * Constructed using the Builder pattern.
 */
public final class SessionConfig {

    private final String sessionId;
    private final boolean open;
    private final boolean closed;
    private final SessionWindow window;
    private final OtpMode otpMode;
    private final int otpStepSeconds;
    private final byte[] sessionSecret;
    private final String staticOtpCode;
    private final GeoPoint anchor;
    private final double anchorAccuracyM;
    private final boolean calibratedRoom;
    private final double radiusM;
    private final double hardRejectRadiusM;
    private final boolean bleEnabled;
    private final Map<String, Integer> wifiBaseline;

    private SessionConfig(Builder builder) {
        this.sessionId = Objects.requireNonNull(builder.sessionId, "sessionId is required");
        this.open = builder.open;
        this.closed = builder.closed;
        this.window = Objects.requireNonNull(builder.window, "window is required");
        this.otpMode = Objects.requireNonNull(builder.otpMode, "otpMode is required");
        this.otpStepSeconds = builder.otpStepSeconds;
        this.sessionSecret = builder.sessionSecret == null ? new byte[0] : builder.sessionSecret.clone();
        this.staticOtpCode = builder.staticOtpCode;
        this.anchor = Objects.requireNonNull(builder.anchor, "anchor is required");
        this.anchorAccuracyM = builder.anchorAccuracyM;
        this.calibratedRoom = builder.calibratedRoom;
        this.radiusM = builder.radiusM;
        this.hardRejectRadiusM = builder.hardRejectRadiusM;
        this.bleEnabled = builder.bleEnabled;
        this.wifiBaseline = Collections.unmodifiableMap(new HashMap<>(builder.wifiBaseline));
    }

    public static Builder builder() {
        return new Builder();
    }

    public String sessionId() { return sessionId; }
    public boolean isOpen() { return open; }
    public boolean isClosed() { return closed; }
    public SessionWindow window() { return window; }
    public OtpMode otpMode() { return otpMode; }
    public int otpStepSeconds() { return otpStepSeconds; }
    public byte[] sessionSecret() { return sessionSecret.clone(); }
    public String staticOtpCode() { return staticOtpCode; }
    public GeoPoint anchor() { return anchor; }
    public double anchorAccuracyM() { return anchorAccuracyM; }
    public boolean calibratedRoom() { return calibratedRoom; }
    public double radiusM() { return radiusM; }
    public double hardRejectRadiusM() { return hardRejectRadiusM; }
    public boolean bleEnabled() { return bleEnabled; }
    public Map<String, Integer> wifiBaseline() { return wifiBaseline; }

    public static final class Builder {
        private String sessionId;
        private boolean open = true;
        private boolean closed = false;
        private SessionWindow window;
        private OtpMode otpMode = OtpMode.ROTATING;
        private int otpStepSeconds = 30;
        private byte[] sessionSecret;
        private String staticOtpCode;
        private GeoPoint anchor;
        private double anchorAccuracyM = 10.0;
        private boolean calibratedRoom = true;
        private double radiusM = 50.0;
        private double hardRejectRadiusM = 120.0;
        private boolean bleEnabled = true;
        private Map<String, Integer> wifiBaseline = Map.of();

        public Builder sessionId(String sessionId) { this.sessionId = sessionId; return this; }
        public Builder open(boolean open) { this.open = open; return this; }
        public Builder closed(boolean closed) { this.closed = closed; return this; }
        public Builder window(SessionWindow window) { this.window = window; return this; }
        public Builder otpMode(OtpMode otpMode) { this.otpMode = otpMode; return this; }
        public Builder otpStepSeconds(int otpStepSeconds) { this.otpStepSeconds = otpStepSeconds; return this; }
        public Builder sessionSecret(byte[] sessionSecret) {
            this.sessionSecret = sessionSecret == null ? null : Arrays.copyOf(sessionSecret, sessionSecret.length);
            return this;
        }
        public Builder staticOtpCode(String staticOtpCode) { this.staticOtpCode = staticOtpCode; return this; }
        public Builder anchor(GeoPoint anchor) { this.anchor = anchor; return this; }
        public Builder anchorAccuracyM(double anchorAccuracyM) { this.anchorAccuracyM = anchorAccuracyM; return this; }
        public Builder calibratedRoom(boolean calibratedRoom) { this.calibratedRoom = calibratedRoom; return this; }
        public Builder radiusM(double radiusM) { this.radiusM = radiusM; return this; }
        public Builder hardRejectRadiusM(double hardRejectRadiusM) { this.hardRejectRadiusM = hardRejectRadiusM; return this; }
        public Builder bleEnabled(boolean bleEnabled) { this.bleEnabled = bleEnabled; return this; }
        public Builder wifiBaseline(Map<String, Integer> wifiBaseline) {
            this.wifiBaseline = wifiBaseline == null ? Map.of() : wifiBaseline;
            return this;
        }

        public SessionConfig build() {
            if (radiusM <= 0 || hardRejectRadiusM < radiusM) {
                throw new IllegalArgumentException("Invalid geofence radii");
            }
            return new SessionConfig(this);
        }
    }
}
