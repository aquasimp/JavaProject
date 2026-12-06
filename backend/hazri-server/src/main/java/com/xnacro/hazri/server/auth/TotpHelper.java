package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.core.crypto.ConstantTime;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Locale;

/**
 * RFC 6238 HMAC-SHA1 TOTP helper for optional teacher 2FA ({@code hazri.features.teacher-totp-enabled}).
 */
public final class TotpHelper {

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int STEP_SECONDS = 30;
    private static final int CODE_MODULO = 1_000_000;

    private TotpHelper() {
    }

    public static String encodeBase32(byte[] data) {
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                bitsLeft -= 5;
                out.append(BASE32_ALPHABET.charAt(index));
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            out.append(BASE32_ALPHABET.charAt(index));
        }
        return out.toString();
    }

    public static byte[] decodeBase32(String base32) {
        String clean = base32.trim().replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
        int byteCount = (clean.length() * 5) / 8;
        byte[] result = new byte[byteCount];
        int buffer = 0;
        int bitsLeft = 0;
        int pos = 0;
        for (int i = 0; i < clean.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(clean.charAt(i));
            if (val < 0) {
                throw new IllegalArgumentException("Invalid Base32 character in TOTP secret");
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                result[pos++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return result;
    }

    public static String codeAtStep(byte[] secretBytes, long timeStep) {
        byte[] msg = ByteBuffer.allocate(8).putLong(timeStep).array();
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA1"));
            byte[] hash = mac.doFinal(msg);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % CODE_MODULO;
            return String.format(Locale.ROOT, "%06d", otp);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("TOTP computation failed", ex);
        }
    }

    public static boolean verify(byte[] secretBytes, String candidateCode, Instant at) {
        if (candidateCode == null) {
            return false;
        }
        String trimmed = candidateCode.trim();
        if (trimmed.length() != 6) {
            return false;
        }
        long step = Math.floorDiv(at.getEpochSecond(), STEP_SECONDS);
        boolean matched = false;
        for (long delta = -1; delta <= 1; delta++) {
            String expected = codeAtStep(secretBytes, step + delta);
            if (ConstantTime.equals(expected, trimmed)) {
                matched = true;
            }
        }
        return matched;
    }

    public static String buildOtpAuthUri(String email, String base32Secret) {
        String encodedAccount = URLEncoder.encode(email, StandardCharsets.UTF_8);
        return "otpauth://totp/Hazri:" + encodedAccount + "?secret=" + base32Secret
                + "&issuer=Hazri&algorithm=SHA1&digits=6&period=30";
    }
}
