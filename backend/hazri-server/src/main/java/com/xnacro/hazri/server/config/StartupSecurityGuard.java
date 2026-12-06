package com.xnacro.hazri.server.config;

import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.server.device.AttestationVerifierConfig;
import com.xnacro.hazri.server.device.DevAttestationVerifier;
import com.xnacro.hazri.server.device.DeviceAttestationVerifier;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fail-closed startup guard enforcing that the {@code prod} profile can NEVER run with
 * {@link DevAttestationVerifier}, {@link SecurityMode#DEMO}, default dev secrets, or missing trust anchors (§0, §5.5, §9, §11).
 */
@Component
public class StartupSecurityGuard {

    private static final String DEFAULT_JWT = "dev-only-jwt-secret-change-me-at-least-32-bytes-long!!";
    private static final String DEFAULT_CRYPTO = "ZGV2LW9ubHktMzItYnl0ZS1hZXMtZ2NtLWtleS0wMDAx";
    private static final String DEFAULT_PEPPER = "dev-only-pepper-change-me-before-prod";

    private final Environment environment;
    private final HazriProperties properties;
    private final DeviceAttestationVerifier attestationVerifier;
    private final AttestationVerifierConfig.TrustAnchorStore trustAnchorStore;

    public StartupSecurityGuard(
            Environment environment,
            HazriProperties properties,
            DeviceAttestationVerifier attestationVerifier,
            AttestationVerifierConfig.TrustAnchorStore trustAnchorStore
    ) {
        this.environment = environment;
        this.properties = properties;
        this.attestationVerifier = attestationVerifier;
        this.trustAnchorStore = trustAnchorStore;
    }

    @PostConstruct
    public void validateProductionReadiness() {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        if (attestationVerifier instanceof DevAttestationVerifier) {
            throw new IllegalStateException("SECURITY VIOLATION: DevAttestationVerifier is forbidden under prod profile");
        }
        if (properties.security().mode() != SecurityMode.STRICT) {
            throw new IllegalStateException("SECURITY VIOLATION: hazri.security.mode must be STRICT under prod profile");
        }
        if (properties.security().allowCredentialFallback()) {
            throw new IllegalStateException("SECURITY VIOLATION: hazri.security.allow-credential-fallback must be false under prod profile");
        }
        HazriProperties.Security.Secrets secrets = properties.security().secrets();
        if (isWeakOrDefault(secrets.jwtSecret(), DEFAULT_JWT, 32)) {
            throw new IllegalStateException("SECURITY VIOLATION: HAZRI_JWT_SECRET missing, too short (<32), or default in prod");
        }
        if (isWeakOrDefault(secrets.cryptoMasterKey(), DEFAULT_CRYPTO, 16)) {
            throw new IllegalStateException("SECURITY VIOLATION: HAZRI_CRYPTO_MASTER_KEY missing or default in prod");
        }
        if (isWeakOrDefault(secrets.hashPepper(), DEFAULT_PEPPER, 16)) {
            throw new IllegalStateException("SECURITY VIOLATION: HAZRI_HASH_PEPPER missing or default in prod");
        }
        if (trustAnchorStore.count() == 0) {
            throw new IllegalStateException("SECURITY VIOLATION: No attestation root certificates loaded in prod");
        }
        List<String> allowedSigners = properties.security().attestation().allowedSigningCertSha256();
        if (allowedSigners == null || allowedSigners.stream().allMatch(s -> s == null || s.isBlank())) {
            throw new IllegalStateException("SECURITY VIOLATION: allowed-signing-cert-sha256 must be configured in prod");
        }
    }

    private static boolean isWeakOrDefault(String value, String devDefault, int minLength) {
        return value == null || value.isBlank() || value.length() < minLength
                || value.equals(devDefault) || value.startsWith("dev-only-");
    }
}
