package com.xnacro.hazri.server.device;

import java.util.List;

/**
 * Abstraction for verifying device-bound EC P-256 public keys and Android Keystore attestation chains (§5.5, §8).
 */
public interface DeviceAttestationVerifier {

    AttestationResult verify(
            byte[] publicKeyDer,
            List<String> attestationChainBase64,
            String expectedNonce,
            boolean clientCredentialFallbackRequested
    );
}
