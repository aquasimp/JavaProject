package com.xnacro.hazri.server.common;

import com.xnacro.hazri.server.config.HazriProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/**
 * Platform-standard cryptographic helpers for AES-256-GCM secret encryption at rest,
 * constant-random token generation, and peppered SHA-256 hashing (IPs, BSSIDs, tokens).
 */
@Service
public class CryptoService {

    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKey masterKey;
    private final String pepper;

    public CryptoService(HazriProperties properties) {
        String keyB64 = properties.security().secrets().cryptoMasterKey();
        byte[] rawKey;
        if (keyB64 == null || keyB64.isBlank()) {
            rawKey = new byte[32];
        } else {
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(keyB64);
            } catch (IllegalArgumentException ex) {
                decoded = keyB64.getBytes(StandardCharsets.UTF_8);
            }
            rawKey = sha256Bytes(decoded);
        }
        this.masterKey = new SecretKeySpec(rawKey, "AES");
        String configuredPepper = properties.security().secrets().hashPepper();
        this.pepper = configuredPepper == null ? "" : configuredPepper;
    }

    /**
     * Generates {@code byteCount} cryptographically random bytes.
     */
    public byte[] randomBytes(int byteCount) {
        byte[] out = new byte[byteCount];
        secureRandom.nextBytes(out);
        return out;
    }

    /**
     * Generates a URL-safe random token string.
     */
    public String randomUrlToken(int byteCount) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(byteCount));
    }

    /**
     * Encrypts plaintext bytes using AES-GCM with a fresh random 96-bit nonce.
     * Format: base64(iv[12] || ciphertext+tag).
     */
    public String encryptAesGcm(byte[] plaintext) {
        byte[] iv = randomBytes(GCM_IV_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("AES-GCM encryption failed", ex);
        }
    }

    /**
     * Decrypts a base64(iv || ciphertext+tag) payload back into plaintext bytes.
     */
    public byte[] decryptAesGcm(String encryptedBase64) {
        byte[] combined = Base64.getDecoder().decode(encryptedBase64);
        if (combined.length <= GCM_IV_BYTES) {
            throw new IllegalArgumentException("Malformed ciphertext");
        }
        byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(combined, GCM_IV_BYTES, combined.length);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("AES-GCM decryption failed", ex);
        }
    }

    /**
     * Computes a lowercase hex SHA-256 digest of {@code pepper + "|" + value}.
     */
    public String hashWithPepper(String value) {
        String input = pepper + "|" + (value == null ? "" : value);
        return sha256Hex(input.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Computes a raw SHA-256 lowercase hex digest.
     */
    public static String sha256Hex(byte[] input) {
        byte[] digest = sha256Bytes(input);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
        }
        return sb.toString();
    }

    private static byte[] sha256Bytes(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
