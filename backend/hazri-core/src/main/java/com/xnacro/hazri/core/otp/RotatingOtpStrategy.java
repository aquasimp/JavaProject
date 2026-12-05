package com.xnacro.hazri.core.otp;

import com.xnacro.hazri.core.crypto.ConstantTime;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

/**
 * Strategy implementation for time-based rotating 6-digit OTPs using RFC 4226/6238
 * dynamic truncation over HMAC-SHA256.
 * Accepts only the current step and the immediately preceding step.
 */
public final class RotatingOtpStrategy implements OtpStrategy {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int DEFAULT_DIGITS = 6;

    private final byte[] secret;
    private final int stepSeconds;
    private final int digits;

    public RotatingOtpStrategy(byte[] secret, int stepSeconds) {
        this(secret, stepSeconds, DEFAULT_DIGITS);
    }

    public RotatingOtpStrategy(byte[] secret, int stepSeconds, int digits) {
        if (secret == null || secret.length < 16) {
            throw new IllegalArgumentException("Session OTP secret must be at least 16 bytes");
        }
        if (stepSeconds != 15 && stepSeconds != 30 && stepSeconds != 60) {
            throw new IllegalArgumentException("stepSeconds must be 15, 30, or 60");
        }
        if (digits < 4 || digits > 8) {
            throw new IllegalArgumentException("digits must be between 4 and 8");
        }
        this.secret = Arrays.copyOf(secret, secret.length);
        this.stepSeconds = stepSeconds;
        this.digits = digits;
    }

    @Override
    public String currentCode(Instant at) {
        long step = Math.floorDiv(at.getEpochSecond(), stepSeconds);
        return codeForStep(step);
    }

    @Override
    public Instant validUntil(Instant at) {
        long step = Math.floorDiv(at.getEpochSecond(), stepSeconds);
        return Instant.ofEpochSecond((step + 1L) * stepSeconds);
    }

    @Override
    public boolean verify(String candidateCode, Instant at) {
        if (candidateCode == null || candidateCode.length() != digits) {
            return false;
        }
        long currentStep = Math.floorDiv(at.getEpochSecond(), stepSeconds);
        String current = codeForStep(currentStep);
        String previous = codeForStep(currentStep - 1L);
        // Evaluate both constant-time checks so timing does not leak which step matched.
        boolean matchCurrent = ConstantTime.equals(current, candidateCode);
        boolean matchPrevious = ConstantTime.equals(previous, candidateCode);
        return matchCurrent || matchPrevious;
    }

    @Override
    public OtpMode mode() {
        return OtpMode.ROTATING;
    }

    /**
     * Exposes step-level generation deterministically for RFC-style verification tests.
     */
    public String codeForStep(long step) {
        byte[] counterBytes = ByteBuffer.allocate(Long.BYTES).putLong(step).array();
        byte[] hmac = computeHmacSha256(secret, counterBytes);
        int offset = hmac[hmac.length - 1] & 0x0F;
        int binary = ((hmac[offset] & 0x7F) << 24)
                | ((hmac[offset + 1] & 0xFF) << 16)
                | ((hmac[offset + 2] & 0xFF) << 8)
                | (hmac[offset + 3] & 0xFF);
        int mod = (int) Math.pow(10, digits);
        int otp = binary % mod;
        return String.format(Locale.ROOT, "%0" + digits + "d", otp);
    }

    private static byte[] computeHmacSha256(byte[] key, byte[] message) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            return mac.doFinal(message);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 unavailable", ex);
        }
    }
}
