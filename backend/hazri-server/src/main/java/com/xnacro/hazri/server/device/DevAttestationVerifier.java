package com.xnacro.hazri.server.device;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.X509EncodedKeySpec;
import java.util.List;
import java.util.Map;

/**
 * DEMO/emulator-only attestation verifier that validates EC key structure without requiring
 * Google hardware trust anchors. Startup guard refuses to run this verifier under the {@code prod} profile (§5.5).
 */
public class DevAttestationVerifier implements DeviceAttestationVerifier {

    private static final Logger log = LoggerFactory.getLogger(DevAttestationVerifier.class);

    private final ObjectMapper objectMapper;
    private final boolean allowCredentialFallback;

    public DevAttestationVerifier(ObjectMapper objectMapper, boolean allowCredentialFallback) {
        this.objectMapper = objectMapper;
        this.allowCredentialFallback = allowCredentialFallback;
    }

    @Override
    public AttestationResult verify(
            byte[] publicKeyDer,
            List<String> attestationChainBase64,
            String expectedNonce,
            boolean clientCredentialFallbackRequested
    ) {
        if (publicKeyDer == null || publicKeyDer.length == 0) {
            return AttestationResult.failed("Missing public key");
        }
        try {
            KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(publicKeyDer));
        } catch (GeneralSecurityException ex) {
            return AttestationResult.failed("Invalid EC X.509 public key: " + ex.getMessage());
        }

        if (clientCredentialFallbackRequested && !allowCredentialFallback) {
            return AttestationResult.failed("Credential fallback is disabled by server policy");
        }

        log.warn("[DEMO SECURITY] Accepting unverified/emulator key attestation (chainSize={}); MUST NOT RUN IN PROD",
                attestationChainBase64 == null ? 0 : attestationChainBase64.size());

        boolean strongBio = !clientCredentialFallbackRequested;
        String summaryJson = objectMapper.writeValueAsString(Map.of(
                "securityLevel", "DEMO",
                "chainLength", attestationChainBase64 == null ? 0 : attestationChainBase64.size(),
                "strongBiometric", strongBio
        ));
        return new AttestationResult(
                true,
                DeviceTrustLevel.DEMO,
                strongBio,
                clientCredentialFallbackRequested,
                false,
                summaryJson,
                null
        );
    }
}
