package com.xnacro.hazri.server;

import com.xnacro.hazri.core.crypto.SignatureVerifier;
import com.xnacro.hazri.server.attendance.AttendanceDtos;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SignedEnvelopeVectorTest {

    @Test
    void sharedSignedEnvelopeVectorVerifiesAndDeserializesStrictly() throws Exception {
        Path vectorPath = List.of(
                Path.of("..", "..", "docs", "test-vectors", "signed-envelope.json"),
                Path.of("..", "docs", "test-vectors", "signed-envelope.json"),
                Path.of("docs", "test-vectors", "signed-envelope.json")
        ).stream().filter(Files::exists).findFirst()
                .orElseThrow(() -> new AssertionError("signed-envelope.json not found"));

        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(Files.readString(vectorPath, StandardCharsets.UTF_8));

        byte[] publicKeyDer = Base64.getDecoder().decode(root.get("publicKeyX509DerBase64").asString());
        String payloadB64Url = root.get("envelope").get("payload").asString();
        String sigB64 = root.get("envelope").get("signature").asString();

        byte[] exactPayloadBytes = Base64.getUrlDecoder().decode(payloadB64Url);
        byte[] derSig = Base64.getDecoder().decode(sigB64);

        assertThat(SignatureVerifier.verifyEcdsaSha256(publicKeyDer, exactPayloadBytes, derSig)).isTrue();

        AttendanceDtos.SignedAttendancePayload parsed = mapper.readValue(
                exactPayloadBytes, AttendanceDtos.SignedAttendancePayload.class);
        assertThat(parsed.v()).isEqualTo(1);
        assertThat(parsed.sessionId()).isEqualTo(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        assertThat(parsed.studentId()).isEqualTo(UUID.fromString("22222222-2222-2222-2222-222222222222"));
        assertThat(parsed.otp()).isEqualTo("482913");

        byte[] tampered = exactPayloadBytes.clone();
        tampered[tampered.length - 2] ^= 0x01;
        assertThat(SignatureVerifier.verifyEcdsaSha256(publicKeyDer, tampered, derSig)).isFalse();
    }
}
