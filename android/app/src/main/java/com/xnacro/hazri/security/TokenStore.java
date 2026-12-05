package com.xnacro.hazri.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import com.google.gson.Gson;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.data.remote.dto.AuthDtos;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypts JWT access/refresh tokens and user session state at rest using an Android Keystore
 * AES-256-GCM key with a fresh 96-bit random IV per write (§10.5).
 */
public final class TokenStore {

    private static final String PREFS_NAME = "hazri_secure_session";
    private static final String KEY_SESSION_ENC = "session_enc";
    private static final String KEY_TRUST_LEVEL = "device_trust_level";
    private static final String KEY_LANGUAGE = "ui_language";
    private static final String KEY_DEBUG_BASE_URL = "debug_base_url";
    private static final String KEY_DEMO_CONSENT = "privacy_accepted";
    private static final String AES_KEY_ALIAS = "hazri_token_aes_key";
    private static final int GCM_IV_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    public static final class SessionState {
        public String accessToken;
        public String refreshToken;
        public String accessExpiresAt;
        public String userId;
        public String role;
        public String fullName;
        public String email;
        public String rollNo;
        public String employeeId;
        public String deviceKeyId;
    }

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();
    private SessionState cached;

    public TokenStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public synchronized void saveAuth(AuthDtos.AuthResponse auth) {
        if (auth == null || auth.user == null) {
            return;
        }
        SessionState state = new SessionState();
        state.accessToken = auth.accessToken;
        state.refreshToken = auth.refreshToken;
        state.accessExpiresAt = auth.accessExpiresAt;
        state.userId = auth.user.id;
        state.role = auth.user.role;
        state.fullName = auth.user.fullName;
        state.email = auth.user.email;
        state.rollNo = auth.user.rollNo;
        state.employeeId = auth.user.employeeId;
        state.deviceKeyId = auth.user.deviceKeyId;
        persistSession(state);
    }

    public synchronized SessionState getSession() {
        if (cached != null) {
            return cached;
        }
        String enc = prefs.getString(KEY_SESSION_ENC, null);
        if (enc == null || enc.isEmpty()) {
            return null;
        }
        try {
            String json = decrypt(enc);
            cached = gson.fromJson(json, SessionState.class);
            return cached;
        } catch (Exception ex) {
            clearAuth();
            return null;
        }
    }

    public synchronized String getAccessToken() {
        SessionState s = getSession();
        return s != null ? s.accessToken : null;
    }

    public synchronized String getRefreshToken() {
        SessionState s = getSession();
        return s != null ? s.refreshToken : null;
    }

    public synchronized String getDeviceKeyId() {
        SessionState s = getSession();
        return s != null ? s.deviceKeyId : null;
    }

    public synchronized boolean isLoggedIn() {
        SessionState s = getSession();
        return s != null && s.accessToken != null && !s.accessToken.isEmpty() && s.role != null;
    }

    public synchronized void clearAuth() {
        cached = null;
        prefs.edit().remove(KEY_SESSION_ENC).apply();
    }

    public synchronized void saveTrustLevel(String trustLevel) {
        prefs.edit().putString(KEY_TRUST_LEVEL, trustLevel).apply();
    }

    public synchronized String getTrustLevel() {
        return prefs.getString(KEY_TRUST_LEVEL, null);
    }

    public synchronized boolean isDemoSecurityMode() {
        return "DEMO".equalsIgnoreCase(getTrustLevel());
    }

    public synchronized void setLanguage(String langCode) {
        prefs.edit().putString(KEY_LANGUAGE, langCode).apply();
    }

    public synchronized String getLanguage() {
        return prefs.getString(KEY_LANGUAGE, "en");
    }

    public synchronized void setPrivacyAccepted(boolean accepted) {
        prefs.edit().putBoolean(KEY_DEMO_CONSENT, accepted).apply();
    }

    public synchronized boolean isPrivacyAccepted() {
        return prefs.getBoolean(KEY_DEMO_CONSENT, false);
    }

    public synchronized String getApiBaseUrl() {
        if (BuildConfig.DEBUG) {
            String custom = prefs.getString(KEY_DEBUG_BASE_URL, null);
            if (custom != null && !custom.trim().isEmpty()) {
                return custom.endsWith("/") ? custom : custom + "/";
            }
        }
        return BuildConfig.API_BASE_URL;
    }

    public synchronized void setDebugApiBaseUrl(String url) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        if (url == null || url.trim().isEmpty()) {
            prefs.edit().remove(KEY_DEBUG_BASE_URL).apply();
        } else {
            prefs.edit().putString(KEY_DEBUG_BASE_URL, url.trim()).apply();
        }
    }

    private void persistSession(SessionState state) {
        try {
            String json = gson.toJson(state);
            String encrypted = encrypt(json);
            prefs.edit().putString(KEY_SESSION_ENC, encrypted).apply();
            this.cached = state;
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt session tokens in Keystore", ex);
        }
    }

    private String encrypt(String plaintext) throws GeneralSecurityException {
        SecretKey key = getOrCreateAesKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        ByteBuffer buf = ByteBuffer.allocate(iv.length + ct.length);
        buf.put(iv);
        buf.put(ct);
        return Base64.getEncoder().encodeToString(buf.array());
    }

    private String decrypt(String encoded) throws GeneralSecurityException {
        byte[] all = Base64.getDecoder().decode(encoded);
        if (all.length <= GCM_IV_LEN) {
            throw new GeneralSecurityException("Corrupt encrypted token payload");
        }
        byte[] iv = new byte[GCM_IV_LEN];
        byte[] ct = new byte[all.length - GCM_IV_LEN];
        System.arraycopy(all, 0, iv, 0, GCM_IV_LEN);
        System.arraycopy(all, GCM_IV_LEN, ct, 0, ct.length);

        SecretKey key = getOrCreateAesKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] plain = cipher.doFinal(ct);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private SecretKey getOrCreateAesKey() throws GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        try {
            ks.load(null);
            if (ks.containsAlias(AES_KEY_ALIAS)) {
                KeyStore.SecretKeyEntry entry = (KeyStore.SecretKeyEntry) ks.getEntry(AES_KEY_ALIAS, null);
                if (entry != null) {
                    return entry.getSecretKey();
                }
            }
        } catch (Exception ignored) {
            // Re-generate below if unavailable.
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                AES_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }
}
