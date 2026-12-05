package com.xnacro.hazri.util;

import com.google.gson.Gson;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;

/**
 * Serializes {@link AttendanceSessionDtos.SignedAttendancePayload} once to exact UTF-8 bytes,
 * encodes it as Base64URL (no padding), and wraps the DER ECDSA-SHA256 signature (§5.8).
 */
public final class SignedEnvelopeBuilder {

    private static final Gson GSON = new Gson();

    private SignedEnvelopeBuilder() {
    }

    public static byte[] serializePayloadBytes(AttendanceSessionDtos.SignedAttendancePayload payload) {
        return GSON.toJson(payload).getBytes(StandardCharsets.UTF_8);
    }

    public static AttendanceSessionDtos.SignedEnvelopeRequest wrap(byte[] exactPayloadBytes, byte[] derSignature) {
        String payloadB64Url = Base64.getUrlEncoder().withoutPadding().encodeToString(exactPayloadBytes);
        String sigB64 = Base64.getEncoder().encodeToString(derSignature);
        return new AttendanceSessionDtos.SignedEnvelopeRequest(payloadB64Url, sigB64);
    }

    public static boolean verifyEnvelope(
            PublicKey publicKey,
            String payloadBase64Url,
            String signatureBase64
    ) {
        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(payloadBase64Url);
            byte[] sigBytes = Base64.getDecoder().decode(signatureBase64);
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(publicKey);
            verifier.update(payloadBytes);
            return verifier.verify(sigBytes);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return false;
        }
    }
}
