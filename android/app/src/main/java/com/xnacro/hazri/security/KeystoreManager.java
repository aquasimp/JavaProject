package com.xnacro.hazri.security;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Manages the student's hardware-backed EC P-256 signing key inside {@code AndroidKeyStore} (§5.5, §10.1):
 * per-use biometric authentication, invalidated on new biometric enrollment, StrongBox preferred with TEE fallback.
 */
public final class KeystoreManager {

    public static final String DEVICE_KEY_ALIAS = "hazri_device_key";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";

    public static final class GeneratedDeviceKey {
        public final String publicKeyDerBase64;
        public final String keyId;
        public final List<String> attestationChainBase64;

        public GeneratedDeviceKey(String publicKeyDerBase64, String keyId, List<String> attestationChainBase64) {
            this.publicKeyDerBase64 = publicKeyDerBase64;
            this.keyId = keyId;
            this.attestationChainBase64 = Collections.unmodifiableList(attestationChainBase64);
        }
    }

    public GeneratedDeviceKey generateAttestedKey(String challengeNonce, boolean allowCredentialFallback)
            throws GeneralSecurityException {
        byte[] challengeBytes = challengeNonce.getBytes(StandardCharsets.UTF_8);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                return generateInternal(challengeBytes, allowCredentialFallback, true);
            } catch (StrongBoxUnavailableException ex) {
                return generateInternal(challengeBytes, allowCredentialFallback, false);
            } catch (RuntimeException ex) {
                // Some TEEs/emulators wrap StrongBox unavailability in ProviderException.
                return generateInternal(challengeBytes, allowCredentialFallback, false);
            }
        }
        return generateInternal(challengeBytes, allowCredentialFallback, false);
    }

    private GeneratedDeviceKey generateInternal(
            byte[] challengeBytes,
            boolean allowCredentialFallback,
            boolean useStrongBox
    ) throws GeneralSecurityException {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE);
        KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
                DEVICE_KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN
        )
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setAttestationChallenge(challengeBytes)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            int authTypes = allowCredentialFallback
                    ? (KeyProperties.AUTH_BIOMETRIC_STRONG | KeyProperties.AUTH_DEVICE_CREDENTIAL)
                    : KeyProperties.AUTH_BIOMETRIC_STRONG;
            builder.setUserAuthenticationParameters(0, authTypes);
        } else {
            builder.setUserAuthenticationValidityDurationSeconds(-1);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && useStrongBox) {
            builder.setIsStrongBoxBacked(true);
        }

        kpg.initialize(builder.build());
        KeyPair kp = kpg.generateKeyPair();

        byte[] pubDer = kp.getPublic().getEncoded();
        String pubB64 = Base64.getEncoder().encodeToString(pubDer);
        String keyId = sha256Hex(pubDer);
        List<String> chain = readCertificateChain();
        return new GeneratedDeviceKey(pubB64, keyId, chain);
    }

    public boolean hasLocalKey() {
        try {
            KeyStore ks = loadKeyStore();
            return ks.containsAlias(DEVICE_KEY_ALIAS);
        } catch (Exception ex) {
            return false;
        }
    }

    public String getLocalKeyId() {
        try {
            KeyStore ks = loadKeyStore();
            Certificate cert = ks.getCertificate(DEVICE_KEY_ALIAS);
            if (cert == null) {
                return null;
            }
            PublicKey pub = cert.getPublicKey();
            return pub == null ? null : sha256Hex(pub.getEncoded());
        } catch (Exception ex) {
            return null;
        }
    }

    public Signature createInitializedSignature() throws GeneralSecurityException {
        KeyStore ks = loadKeyStore();
        PrivateKey privateKey = (PrivateKey) ks.getKey(DEVICE_KEY_ALIAS, null);
        if (privateKey == null) {
            throw new GeneralSecurityException("Bound device key not found in AndroidKeyStore");
        }
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(privateKey);
        return signature;
    }

    private List<String> readCertificateChain() throws GeneralSecurityException {
        KeyStore ks = loadKeyStore();
        Certificate[] chain = ks.getCertificateChain(DEVICE_KEY_ALIAS);
        List<String> encoded = new ArrayList<>();
        if (chain != null) {
            for (Certificate cert : chain) {
                encoded.add(Base64.getEncoder().encodeToString(cert.getEncoded()));
            }
        }
        return encoded;
    }

    private static KeyStore loadKeyStore() throws GeneralSecurityException {
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            return ks;
        } catch (java.io.IOException ex) {
            throw new GeneralSecurityException("Failed to load AndroidKeyStore", ex);
        }
    }

    public static String sha256Hex(byte[] input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            }
            return sb.toString();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
