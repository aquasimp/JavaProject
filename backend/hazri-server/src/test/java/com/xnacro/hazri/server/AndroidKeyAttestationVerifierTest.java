package com.xnacro.hazri.server;

import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.device.AndroidKeyAttestationVerifier;
import com.xnacro.hazri.server.device.AttestationResult;
import com.xnacro.hazri.server.device.DeviceTrustLevel;
import org.bouncycastle.asn1.ASN1Boolean;
import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1Enumerated;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.DERSet;
import org.bouncycastle.asn1.DERTaggedObject;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AndroidKeyAttestationVerifierTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-01T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final String ALLOWED_PKG = "com.xnacro.hazri";
    private static final byte[] SIGNER_DIGEST = sha256("hazri-release-signing-cert".getBytes(StandardCharsets.UTF_8));
    private static final String SIGNER_HEX = toHex(SIGNER_DIGEST);

    @Test
    void acceptsValidTeeChainAndRejectsEveryTamperedVariant() throws Exception {
        KeyPair rootKp = genEcKeyPair();
        KeyPair interKp = genEcKeyPair();
        KeyPair deviceKp = genEcKeyPair();

        X509Certificate rootCert = buildCaCert("CN=Test Attestation Root", rootKp, rootKp, null,
                FIXED_NOW.minusSeconds(3600), FIXED_NOW.plus(Duration.ofDays(365)));
        X509Certificate interCert = buildCaCert("CN=Test Intermediate CA", interKp, rootKp, rootCert,
                FIXED_NOW.minusSeconds(3600), FIXED_NOW.plus(Duration.ofDays(365)));

        AndroidKeyAttestationVerifier verifier = new AndroidKeyAttestationVerifier(
                Set.of(new TrustAnchor(rootCert, null)),
                testProps(List.of(SIGNER_HEX)),
                new ObjectMapper(),
                FIXED_CLOCK
        );

        String nonce = "nonce-attest-123";
        X509Certificate validLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, SIGNER_DIGEST, 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));

        AttestationResult ok = verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(validLeaf, interCert, rootCert),
                nonce,
                false
        );
        assertThat(ok.valid()).isTrue();
        assertThat(ok.trustLevel()).isEqualTo(DeviceTrustLevel.HARDWARE);
        assertThat(ok.strongBiometricRequired()).isTrue();
        assertThat(ok.osPatchExpired()).isFalse();

        // Wrong challenge
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(validLeaf, interCert, rootCert),
                "wrong-nonce",
                false
        ).valid()).isFalse();

        // Software-only level
        X509Certificate softwareLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                0, 0, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, SIGNER_DIGEST, 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(softwareLeaf, interCert, rootCert),
                nonce,
                false
        ).valid()).isFalse();

        // Unlocked bootloader
        X509Certificate unlockedLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), false, 2,
                ALLOWED_PKG, SIGNER_DIGEST, 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(unlockedLeaf, interCert, rootCert),
                nonce,
                false
        ).valid()).isFalse();

        // Wrong package name
        X509Certificate wrongPkgLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                "com.evil.clone", SIGNER_DIGEST, 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(wrongPkgLeaf, interCert, rootCert),
                nonce,
                false
        ).valid()).isFalse();

        // Wrong signing cert digest
        X509Certificate wrongSignerLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, sha256("evil-signer".getBytes(StandardCharsets.UTF_8)), 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(wrongSignerLeaf, interCert, rootCert),
                nonce,
                false
        ).valid()).isFalse();

        // Expired leaf certificate
        X509Certificate expiredLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, SIGNER_DIGEST, 202609,
                FIXED_NOW.minus(Duration.ofDays(10)), FIXED_NOW.minusSeconds(5));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(expiredLeaf, interCert, rootCert),
                nonce,
                false
        ).valid()).isFalse();

        // Untrusted root
        KeyPair rogueKp = genEcKeyPair();
        X509Certificate rogueRoot = buildCaCert("CN=Rogue Root", rogueKp, rogueKp, null,
                FIXED_NOW.minusSeconds(3600), FIXED_NOW.plus(Duration.ofDays(365)));
        X509Certificate rogueLeaf = buildAttestationLeaf(deviceKp, rogueKp, rogueRoot,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, SIGNER_DIGEST, 202609,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        assertThat(verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(rogueLeaf, rogueRoot),
                nonce,
                false
        ).valid()).isFalse();

        // Old OS patch level triggers soft flag
        X509Certificate oldPatchLeaf = buildAttestationLeaf(deviceKp, interKp, interCert,
                1, 1, nonce.getBytes(StandardCharsets.UTF_8), true, 0,
                ALLOWED_PKG, SIGNER_DIGEST, 202301,
                FIXED_NOW.minusSeconds(60), FIXED_NOW.plus(Duration.ofDays(30)));
        AttestationResult oldPatchResult = verifier.verify(
                deviceKp.getPublic().getEncoded(),
                encodeChain(oldPatchLeaf, interCert, rootCert),
                nonce,
                false
        );
        assertThat(oldPatchResult.valid()).isTrue();
        assertThat(oldPatchResult.osPatchExpired()).isTrue();
    }

    private static List<String> encodeChain(X509Certificate... certs) throws Exception {
        return java.util.Arrays.stream(certs)
                .map(c -> {
                    try {
                        return Base64.getEncoder().encodeToString(c.getEncoded());
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                })
                .toList();
    }

    static X509Certificate temporaryTestRoot() throws Exception {
        KeyPair pair = genEcKeyPair();
        Instant now = Instant.now();
        return buildCaCert("CN=Hazri ephemeral test CA", pair, pair, null,
                now.minusSeconds(60), now.plus(Duration.ofDays(1)));
    }

    private static X509Certificate buildCaCert(
            String subjectDn,
            KeyPair subjectKp,
            KeyPair issuerKp,
            X509Certificate issuerCert,
            Instant notBefore,
            Instant notAfter
    ) throws Exception {
        X500Name issuerName = issuerCert == null
                ? new X500Name(subjectDn)
                : new X500Name(issuerCert.getSubjectX500Principal().getName());
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                issuerName,
                BigInteger.valueOf(System.nanoTime()),
                Date.from(notBefore),
                Date.from(notAfter),
                new X500Name(subjectDn),
                subjectKp.getPublic()
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        builder.addExtension(Extension.subjectKeyIdentifier, false,
                extUtils.createSubjectKeyIdentifier(subjectKp.getPublic()));
        if (issuerCert != null) {
            builder.addExtension(Extension.authorityKeyIdentifier, false,
                    extUtils.createAuthorityKeyIdentifier(issuerCert));
        }
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA").build(issuerKp.getPrivate());
        return new JcaX509CertificateConverter().getCertificate(builder.build(signer));
    }

    private static X509Certificate buildAttestationLeaf(
            KeyPair deviceKp,
            KeyPair issuerKp,
            X509Certificate issuerCert,
            int attestationSecurityLevel,
            int keymasterSecurityLevel,
            byte[] challenge,
            boolean deviceLocked,
            int verifiedBootState,
            String packageName,
            byte[] signerDigest,
            int osPatchLevel,
            Instant notBefore,
            Instant notAfter
    ) throws Exception {
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                new X500Name(issuerCert.getSubjectX500Principal().getName()),
                BigInteger.valueOf(System.nanoTime()),
                Date.from(notBefore),
                Date.from(notAfter),
                new X500Name("CN=Android Keystore Key"),
                deviceKp.getPublic()
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        builder.addExtension(Extension.authorityKeyIdentifier, false,
                extUtils.createAuthorityKeyIdentifier(issuerCert));

        ASN1EncodableVector pkgInfo = new ASN1EncodableVector();
        pkgInfo.add(new DEROctetString(packageName.getBytes(StandardCharsets.UTF_8)));
        pkgInfo.add(new ASN1Integer(1));
        ASN1EncodableVector pkgInfos = new ASN1EncodableVector();
        pkgInfos.add(new DERSequence(pkgInfo));

        ASN1EncodableVector sigDigests = new ASN1EncodableVector();
        sigDigests.add(new DEROctetString(signerDigest));

        ASN1EncodableVector appIdSeq = new ASN1EncodableVector();
        appIdSeq.add(new DERSet(pkgInfos));
        appIdSeq.add(new DERSet(sigDigests));

        ASN1EncodableVector swList = new ASN1EncodableVector();
        swList.add(new DERTaggedObject(true, 709, new DEROctetString(new DERSequence(appIdSeq).getEncoded())));

        ASN1EncodableVector rot = new ASN1EncodableVector();
        rot.add(new DEROctetString(new byte[32]));
        rot.add(ASN1Boolean.getInstance(deviceLocked));
        rot.add(new ASN1Enumerated(verifiedBootState));
        rot.add(new DEROctetString(new byte[32]));

        ASN1EncodableVector teeList = new ASN1EncodableVector();
        teeList.add(new DERTaggedObject(true, 1, new DERSet(new ASN1Integer(2))));
        teeList.add(new DERTaggedObject(true, 2, new ASN1Integer(3)));
        teeList.add(new DERTaggedObject(true, 504, new ASN1Integer(2)));
        teeList.add(new DERTaggedObject(true, 702, new ASN1Integer(0)));
        teeList.add(new DERTaggedObject(true, 704, new DERSequence(rot)));
        teeList.add(new DERTaggedObject(true, 706, new ASN1Integer(osPatchLevel)));

        ASN1EncodableVector keyDesc = new ASN1EncodableVector();
        keyDesc.add(new ASN1Integer(300));
        keyDesc.add(new ASN1Enumerated(attestationSecurityLevel));
        keyDesc.add(new ASN1Integer(300));
        keyDesc.add(new ASN1Enumerated(keymasterSecurityLevel));
        keyDesc.add(new DEROctetString(challenge));
        keyDesc.add(new DEROctetString(new byte[0]));
        keyDesc.add(new DERSequence(swList));
        keyDesc.add(new DERSequence(teeList));

        builder.addExtension(
                new ASN1ObjectIdentifier(AndroidKeyAttestationVerifier.ATTESTATION_OID),
                false,
                new DERSequence(keyDesc)
        );
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA").build(issuerKp.getPrivate());
        return new JcaX509CertificateConverter().getCertificate(builder.build(signer));
    }

    private static KeyPair genEcKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        return kpg.generateKeyPair();
    }

    private static HazriProperties testProps(List<String> allowedSigners) {
        return new HazriProperties(
                new HazriProperties.Security(
                        SecurityMode.STRICT,
                        false,
                        new HazriProperties.Security.Jwt(Duration.ofMinutes(15), Duration.ofDays(30)),
                        new HazriProperties.Security.Otp(30, 6, 5),
                        new HazriProperties.Security.Challenge(60, 2000),
                        new HazriProperties.Security.Geofence(50, 120, 50, 30, 50, 25, 15000, 3, 8),
                        new HazriProperties.Security.RoomProof(
                                new HazriProperties.Security.RoomProof.Ble(30, 1, -95, 6000),
                                new HazriProperties.Security.RoomProof.Wifi(3, 0.35, 0.15, 20000)
                        ),
                        new HazriProperties.Security.Risk(40, 100),
                        new HazriProperties.Security.Attestation(ALLOWED_PKG, allowedSigners, 12, "classpath:attestation/roots/"),
                        new HazriProperties.Security.RateLimit(10, 6, 6),
                        new HazriProperties.Security.Secrets("test-jwt-secret-32-bytes-minimum!!", "test-crypto-key", "test-pepper"),
                        new HazriProperties.Security.Cors(List.of())
                ),
                new HazriProperties.Attendance(10, 5, 75),
                new HazriProperties.Privacy(30),
                new HazriProperties.Features(false, false, false, false),
                "Asia/Kolkata"
        );
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b & 0xFF));
        }
        return sb.toString();
    }
}
