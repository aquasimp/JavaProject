package com.xnacro.hazri.data.remote.dto;

import java.util.List;

/**
 * Device challenge, key attestation binding, and teacher device-approval DTOs.
 */
public final class DeviceDtos {

    private DeviceDtos() {
    }

    public static class DeviceChallengeResponse {
        public String challengeId;
        public String nonce;
        public String expiresAt;
    }

    public static class BindDeviceRequest {
        public final String challengeId;
        public final String publicKeyDer;
        public final List<String> attestationChain;
        public final String deviceModel;
        public final String osVersion;
        public final boolean credentialFallback;

        public BindDeviceRequest(
                String challengeId,
                String publicKeyDer,
                List<String> attestationChain,
                String deviceModel,
                String osVersion,
                boolean credentialFallback
        ) {
            this.challengeId = challengeId;
            this.publicKeyDer = publicKeyDer;
            this.attestationChain = attestationChain;
            this.deviceModel = deviceModel;
            this.osVersion = osVersion;
            this.credentialFallback = credentialFallback;
        }
    }

    public static class DeviceBindingResponse {
        public String id;
        public String studentId;
        public String studentName;
        public String rollNo;
        public String keyId;
        public String trustLevel;
        public String status;
        public String deviceModel;
        public String osVersion;
        public boolean strongBiometric;
        public boolean credentialFallback;
        public String boundAt;
        public AuthDtos.AuthResponse auth;
    }
}
