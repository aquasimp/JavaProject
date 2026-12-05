package com.xnacro.hazri.server.device;

import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.server.config.HazriProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateFactory;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;

/**
 * Loads Google Hardware Attestation trust anchors and selects the active {@link DeviceAttestationVerifier}
 * implementation based on {@code hazri.security.mode}.
 */
@Configuration
public class AttestationVerifierConfig {

    /**
     * Holder for loaded attestation trust anchors so startup checks can inspect count without registering
     * a second {@link DeviceAttestationVerifier} bean.
     */
    public record TrustAnchorStore(Set<TrustAnchor> anchors) {
        public int count() {
            return anchors.size();
        }
    }

    @Bean
    public TrustAnchorStore attestationTrustAnchorStore(HazriProperties properties) {
        String basePath = properties.security().attestation().trustAnchorsPath();
        if (basePath == null || basePath.isBlank()) {
            return new TrustAnchorStore(Set.of());
        }
        String pattern = basePath.endsWith("/") ? basePath + "*.pem" : basePath + "/*.pem";
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Set<TrustAnchor> anchors = new HashSet<>();
        try {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            for (Resource resource : resolver.getResources(pattern)) {
                try (InputStream in = resource.getInputStream()) {
                    X509Certificate cert = (X509Certificate) cf.generateCertificate(in);
                    anchors.add(new TrustAnchor(cert, null));
                }
            }
        } catch (IOException | GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to load attestation trust anchors from " + pattern, ex);
        }
        return new TrustAnchorStore(Set.copyOf(anchors));
    }

    @Bean
    @ConditionalOnMissingBean(DeviceAttestationVerifier.class)
    public DeviceAttestationVerifier deviceAttestationVerifier(
            HazriProperties properties,
            TrustAnchorStore trustAnchorStore,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        if (properties.security().mode() == SecurityMode.STRICT) {
            return new AndroidKeyAttestationVerifier(trustAnchorStore.anchors(), properties, objectMapper, clock);
        }
        return new DevAttestationVerifier(objectMapper, properties.security().allowCredentialFallback());
    }
}
