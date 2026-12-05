package com.xnacro.hazri.security;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;

import androidx.biometric.BiometricManager;

import com.xnacro.hazri.data.remote.dto.DeviceDtos;

import java.security.GeneralSecurityException;

/**
 * Checks device lock / biometric readiness and generates attested binding payloads (§5.5, §10.4).
 */
public final class AttestationHelper {

    public static final class DeviceSecurityReadiness {
        public final boolean screenLockSecure;
        public final boolean strongBiometricReady;
        public final boolean credentialFallbackOnly;

        public DeviceSecurityReadiness(boolean screenLockSecure, boolean strongBiometricReady, boolean credentialFallbackOnly) {
            this.screenLockSecure = screenLockSecure;
            this.strongBiometricReady = strongBiometricReady;
            this.credentialFallbackOnly = credentialFallbackOnly;
        }

        public boolean canBind(boolean allowFallback) {
            return screenLockSecure && (strongBiometricReady || allowFallback);
        }
    }

    private final Context context;
    private final KeystoreManager keystoreManager;

    public AttestationHelper(Context context, KeystoreManager keystoreManager) {
        this.context = context.getApplicationContext();
        this.keystoreManager = keystoreManager;
    }

    public DeviceSecurityReadiness checkReadiness() {
        KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        boolean lockSecure = km != null && km.isDeviceSecure();

        BiometricManager bm = BiometricManager.from(context);
        int bioStatus = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        boolean bioReady = bioStatus == BiometricManager.BIOMETRIC_SUCCESS;
        boolean fallbackOnly = !bioReady && lockSecure;
        return new DeviceSecurityReadiness(lockSecure, bioReady, fallbackOnly);
    }

    public DeviceDtos.BindDeviceRequest buildBindRequest(String challengeId, String nonce, boolean useCredentialFallback)
            throws GeneralSecurityException {
        KeystoreManager.GeneratedDeviceKey generated = keystoreManager.generateAttestedKey(nonce, useCredentialFallback);
        String model = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        String osVersion = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
        return new DeviceDtos.BindDeviceRequest(
                challengeId,
                generated.publicKeyDerBase64,
                generated.attestationChainBase64,
                model,
                osVersion,
                useCredentialFallback
        );
    }
}
