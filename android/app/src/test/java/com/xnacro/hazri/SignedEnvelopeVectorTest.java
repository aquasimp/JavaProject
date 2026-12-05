package com.xnacro.hazri;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.util.SignedEnvelopeBuilder;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies cross-platform cryptographic parity against {@code docs/test-vectors/signed-envelope.json} (§5.8).
 */
public class SignedEnvelopeVectorTest {

    private static final Gson GSON = new Gson();

    private Path resolveVectorFile() {
        String[] candidates = {
                "docs/test-vectors/signed-envelope.json",
                "../docs/test-vectors/signed-envelope.json",
                "../../docs/test-vectors/signed-envelope.json",
                "../../../docs/test-vectors/signed-envelope.json"
        };
        for (String c : candidates) {
            File f = new File(c);
            if (f.isFile()) {
                return f.toPath();
            }
        }
        throw new IllegalStateException("Could not locate docs/test-vectors/signed-envelope.json from " + new File(".").getAbsolutePath());
    }

    @Test
    public void verifiesCanonicalSignedEnvelopeVectorAndRejectsTampering() throws Exception {
        String rawJson = Files.readString(resolveVectorFile(), StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();

        byte[] pubDer = Base64.getDecoder().decode(root.get("publicKeyX509DerBase64").getAsString());
        PublicKey publicKey = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(pubDer));

        JsonObject envelope = root.getAsJsonObject("envelope");
        String expectedPayloadB64Url = envelope.get("payload").getAsString();
        String expectedSignatureB64 = envelope.get("signature").getAsString();

        AttendanceSessionDtos.SignedAttendancePayload payload = GSON.fromJson(
                new String(Base64.getUrlDecoder().decode(expectedPayloadB64Url), StandardCharsets.UTF_8),
                AttendanceSessionDtos.SignedAttendancePayload.class
        );
        assertThat(payload.v).isEqualTo(1);
        assertThat(payload.otp).isEqualTo("482913");
        assertThat(payload.location.samples).hasSize(3);
        assertThat(payload.wifi.scans).hasSize(1);
        assertThat(payload.ble.hits).hasSize(1);

        // Verify exact byte vector from docs/test-vectors/signed-envelope.json
        assertThat(SignedEnvelopeBuilder.verifyEnvelope(publicKey, expectedPayloadB64Url, expectedSignatureB64))
                .isTrue();

        // Tamper one byte in the payload and ensure signature fails verification
        String rawEnvelopeJson = new String(Base64.getUrlDecoder().decode(expectedPayloadB64Url), StandardCharsets.UTF_8);
        String tamperedB64Url = Base64.getUrlEncoder().withoutPadding().encodeToString(
                rawEnvelopeJson.replace("\"482913\"", "\"999999\"").getBytes(StandardCharsets.UTF_8)
        );
        assertThat(SignedEnvelopeBuilder.verifyEnvelope(publicKey, tamperedB64Url, expectedSignatureB64))
                .isFalse();

        // Also test Android single-pass serialize-sign-wrap-verify round-trip (§5.8)
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("EC");
        kpg.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        java.security.KeyPair kp = kpg.generateKeyPair();
        byte[] serializedBytes = SignedEnvelopeBuilder.serializePayloadBytes(payload);
        java.security.Signature signer = java.security.Signature.getInstance("SHA256withECDSA");
        signer.initSign(kp.getPrivate());
        signer.update(serializedBytes);
        AttendanceSessionDtos.SignedEnvelopeRequest wrapped = SignedEnvelopeBuilder.wrap(serializedBytes, signer.sign());
        assertThat(SignedEnvelopeBuilder.verifyEnvelope(kp.getPublic(), wrapped.payload, wrapped.signature)).isTrue();
    }
}
