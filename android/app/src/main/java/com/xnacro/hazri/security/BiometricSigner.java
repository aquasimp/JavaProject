package com.xnacro.hazri.security;

import android.os.Build;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.xnacro.hazri.R;

import java.security.Signature;

/**
 * Unlocks the per-use Keystore private key via {@link BiometricPrompt.CryptoObject}
 * and signs exact attendance payload bytes (§5.8, §10.1).
 */
public final class BiometricSigner {

    public interface Callback {
        void onSigned(byte[] derSignature);

        void onCancelledOrError(String message);
    }

    private final KeystoreManager keystoreManager;

    public BiometricSigner(KeystoreManager keystoreManager) {
        this.keystoreManager = keystoreManager;
    }

    public void authenticateAndSign(
            @NonNull Fragment fragment,
            @NonNull byte[] exactPayloadBytes,
            boolean allowCredentialFallback,
            @NonNull Callback callback
    ) {
        Signature signature;
        try {
            signature = keystoreManager.createInitializedSignature();
        } catch (Exception ex) {
            callback.onCancelledOrError("Device key unavailable or invalidated. Please re-bind your phone.");
            return;
        }

        BiometricPrompt prompt = new BiometricPrompt(
                fragment,
                ContextCompat.getMainExecutor(fragment.requireContext()),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        try {
                            BiometricPrompt.CryptoObject crypto = result.getCryptoObject();
                            Signature unlocked = crypto != null ? crypto.getSignature() : null;
                            if (unlocked == null) {
                                callback.onCancelledOrError("Hardware signature object missing.");
                                return;
                            }
                            unlocked.update(exactPayloadBytes);
                            byte[] derSig = unlocked.sign();
                            callback.onSigned(derSig);
                        } catch (Exception ex) {
                            callback.onCancelledOrError("Failed to sign attendance proof: " + ex.getMessage());
                        }
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        callback.onCancelledOrError(errString.toString());
                    }
                }
        );

        BiometricPrompt.PromptInfo.Builder infoBuilder = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(fragment.getString(R.string.biometric_prompt_title))
                .setSubtitle(fragment.getString(R.string.biometric_prompt_subtitle));

        if (allowCredentialFallback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            infoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.DEVICE_CREDENTIAL
            );
        } else {
            infoBuilder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
            infoBuilder.setNegativeButtonText(fragment.getString(R.string.cancel));
        }

        prompt.authenticate(infoBuilder.build(), new BiometricPrompt.CryptoObject(signature));
    }
}
