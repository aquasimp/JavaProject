package com.xnacro.hazri.core.crypto;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * Verifies DER-encoded ECDSA SHA-256 signatures over exact signed payload bytes.
 */
public final class SignatureVerifier {

    private SignatureVerifier() {
    }

    /**
     * Verifies a DER-encoded ECDSA-SHA256 signature against an X.509-encoded EC public key.
     */
    public static boolean verifyEcdsaSha256(byte[] x509PublicKeyDer, byte[] payloadBytes, byte[] derSignatureBytes) {
        if (x509PublicKeyDer == null || x509PublicKeyDer.length == 0
                || payloadBytes == null || payloadBytes.length == 0
                || derSignatureBytes == null || derSignatureBytes.length == 0) {
            return false;
        }
        try {
            KeyFactory keyFactory = KeyFactory.getInstance("EC");
            PublicKey publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(x509PublicKeyDer));
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(publicKey);
            verifier.update(payloadBytes);
            return verifier.verify(derSignatureBytes);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return false;
        }
    }
}
