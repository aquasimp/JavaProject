package com.xnacro.hazri.core.rules;

/**
 * Immutable verification thresholds matching Appendix A of the specification.
 * Built with sensible production defaults and customizable per deployment/test.
 */
public final class VerificationPolicy {

    private final int otpDigits;
    private final int maxWrongOtpAttempts;
    private final long challengeTtlSeconds;
    private final long minDwellMillis;

    private final double defaultRadiusM;
    private final double hardRejectRadiusM;
    private final double anchorMaxAccuracyM;
    private final double anchorStrongAccuracyM;
    private final double maxAcceptableAccuracyM;
    private final double accuracyCapM;
    private final long maxSampleAgeMs;
    private final int minLocationSamples;
    private final double maxSpeedMps;

    private final int bleStepSeconds;
    private final int bleAcceptPreviousSteps;
    private final int bleMinRssi;

    private final int wifiMinBaselineAps;
    private final double wifiPassSimilarity;
    private final double wifiFailSimilarity;
    private final long wifiMaxScanAgeMs;

    private final int flagThreshold;
    private final int rejectThreshold;
    private final boolean allowCredentialFallback;
    private final int sharedIpClusterThreshold;

    private VerificationPolicy(Builder builder) {
        this.otpDigits = builder.otpDigits;
        this.maxWrongOtpAttempts = builder.maxWrongOtpAttempts;
        this.challengeTtlSeconds = builder.challengeTtlSeconds;
        this.minDwellMillis = builder.minDwellMillis;
        this.defaultRadiusM = builder.defaultRadiusM;
        this.hardRejectRadiusM = builder.hardRejectRadiusM;
        this.anchorMaxAccuracyM = builder.anchorMaxAccuracyM;
        this.anchorStrongAccuracyM = builder.anchorStrongAccuracyM;
        this.maxAcceptableAccuracyM = builder.maxAcceptableAccuracyM;
        this.accuracyCapM = builder.accuracyCapM;
        this.maxSampleAgeMs = builder.maxSampleAgeMs;
        this.minLocationSamples = builder.minLocationSamples;
        this.maxSpeedMps = builder.maxSpeedMps;
        this.bleStepSeconds = builder.bleStepSeconds;
        this.bleAcceptPreviousSteps = builder.bleAcceptPreviousSteps;
        this.bleMinRssi = builder.bleMinRssi;
        this.wifiMinBaselineAps = builder.wifiMinBaselineAps;
        this.wifiPassSimilarity = builder.wifiPassSimilarity;
        this.wifiFailSimilarity = builder.wifiFailSimilarity;
        this.wifiMaxScanAgeMs = builder.wifiMaxScanAgeMs;
        this.flagThreshold = builder.flagThreshold;
        this.rejectThreshold = builder.rejectThreshold;
        this.allowCredentialFallback = builder.allowCredentialFallback;
        this.sharedIpClusterThreshold = builder.sharedIpClusterThreshold;
    }

    public static VerificationPolicy defaults() {
        return new Builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public int otpDigits() { return otpDigits; }
    public int maxWrongOtpAttempts() { return maxWrongOtpAttempts; }
    public long challengeTtlSeconds() { return challengeTtlSeconds; }
    public long minDwellMillis() { return minDwellMillis; }
    public double defaultRadiusM() { return defaultRadiusM; }
    public double hardRejectRadiusM() { return hardRejectRadiusM; }
    public double anchorMaxAccuracyM() { return anchorMaxAccuracyM; }
    public double anchorStrongAccuracyM() { return anchorStrongAccuracyM; }
    public double maxAcceptableAccuracyM() { return maxAcceptableAccuracyM; }
    public double accuracyCapM() { return accuracyCapM; }
    public long maxSampleAgeMs() { return maxSampleAgeMs; }
    public int minLocationSamples() { return minLocationSamples; }
    public double maxSpeedMps() { return maxSpeedMps; }
    public int bleStepSeconds() { return bleStepSeconds; }
    public int bleAcceptPreviousSteps() { return bleAcceptPreviousSteps; }
    public int bleMinRssi() { return bleMinRssi; }
    public int wifiMinBaselineAps() { return wifiMinBaselineAps; }
    public double wifiPassSimilarity() { return wifiPassSimilarity; }
    public double wifiFailSimilarity() { return wifiFailSimilarity; }
    public long wifiMaxScanAgeMs() { return wifiMaxScanAgeMs; }
    public int flagThreshold() { return flagThreshold; }
    public int rejectThreshold() { return rejectThreshold; }
    public boolean allowCredentialFallback() { return allowCredentialFallback; }
    public int sharedIpClusterThreshold() { return sharedIpClusterThreshold; }

    public static final class Builder {
        private int otpDigits = 6;
        private int maxWrongOtpAttempts = 5;
        private long challengeTtlSeconds = 60;
        private long minDwellMillis = 2000;

        private double defaultRadiusM = 50.0;
        private double hardRejectRadiusM = 120.0;
        private double anchorMaxAccuracyM = 50.0;
        private double anchorStrongAccuracyM = 30.0;
        private double maxAcceptableAccuracyM = 50.0;
        private double accuracyCapM = 25.0;
        private long maxSampleAgeMs = 15_000L;
        private int minLocationSamples = 3;
        private double maxSpeedMps = 8.0;

        private int bleStepSeconds = 30;
        private int bleAcceptPreviousSteps = 1;
        private int bleMinRssi = -95;

        private int wifiMinBaselineAps = 3;
        private double wifiPassSimilarity = 0.35;
        private double wifiFailSimilarity = 0.15;
        private long wifiMaxScanAgeMs = 20_000L;

        private int flagThreshold = 40;
        private int rejectThreshold = 100;
        private boolean allowCredentialFallback = false;
        private int sharedIpClusterThreshold = 5;

        public Builder otpDigits(int otpDigits) { this.otpDigits = otpDigits; return this; }
        public Builder maxWrongOtpAttempts(int maxWrongOtpAttempts) { this.maxWrongOtpAttempts = maxWrongOtpAttempts; return this; }
        public Builder challengeTtlSeconds(long challengeTtlSeconds) { this.challengeTtlSeconds = challengeTtlSeconds; return this; }
        public Builder minDwellMillis(long minDwellMillis) { this.minDwellMillis = minDwellMillis; return this; }
        public Builder defaultRadiusM(double defaultRadiusM) { this.defaultRadiusM = defaultRadiusM; return this; }
        public Builder hardRejectRadiusM(double hardRejectRadiusM) { this.hardRejectRadiusM = hardRejectRadiusM; return this; }
        public Builder anchorMaxAccuracyM(double anchorMaxAccuracyM) { this.anchorMaxAccuracyM = anchorMaxAccuracyM; return this; }
        public Builder anchorStrongAccuracyM(double anchorStrongAccuracyM) { this.anchorStrongAccuracyM = anchorStrongAccuracyM; return this; }
        public Builder maxAcceptableAccuracyM(double maxAcceptableAccuracyM) { this.maxAcceptableAccuracyM = maxAcceptableAccuracyM; return this; }
        public Builder accuracyCapM(double accuracyCapM) { this.accuracyCapM = accuracyCapM; return this; }
        public Builder maxSampleAgeMs(long maxSampleAgeMs) { this.maxSampleAgeMs = maxSampleAgeMs; return this; }
        public Builder minLocationSamples(int minLocationSamples) { this.minLocationSamples = minLocationSamples; return this; }
        public Builder maxSpeedMps(double maxSpeedMps) { this.maxSpeedMps = maxSpeedMps; return this; }
        public Builder bleStepSeconds(int bleStepSeconds) { this.bleStepSeconds = bleStepSeconds; return this; }
        public Builder bleAcceptPreviousSteps(int bleAcceptPreviousSteps) { this.bleAcceptPreviousSteps = bleAcceptPreviousSteps; return this; }
        public Builder bleMinRssi(int bleMinRssi) { this.bleMinRssi = bleMinRssi; return this; }
        public Builder wifiMinBaselineAps(int wifiMinBaselineAps) { this.wifiMinBaselineAps = wifiMinBaselineAps; return this; }
        public Builder wifiPassSimilarity(double wifiPassSimilarity) { this.wifiPassSimilarity = wifiPassSimilarity; return this; }
        public Builder wifiFailSimilarity(double wifiFailSimilarity) { this.wifiFailSimilarity = wifiFailSimilarity; return this; }
        public Builder wifiMaxScanAgeMs(long wifiMaxScanAgeMs) { this.wifiMaxScanAgeMs = wifiMaxScanAgeMs; return this; }
        public Builder flagThreshold(int flagThreshold) { this.flagThreshold = flagThreshold; return this; }
        public Builder rejectThreshold(int rejectThreshold) { this.rejectThreshold = rejectThreshold; return this; }
        public Builder allowCredentialFallback(boolean allowCredentialFallback) { this.allowCredentialFallback = allowCredentialFallback; return this; }
        public Builder sharedIpClusterThreshold(int sharedIpClusterThreshold) { this.sharedIpClusterThreshold = sharedIpClusterThreshold; return this; }

        public VerificationPolicy build() {
            return new VerificationPolicy(this);
        }
    }
}
