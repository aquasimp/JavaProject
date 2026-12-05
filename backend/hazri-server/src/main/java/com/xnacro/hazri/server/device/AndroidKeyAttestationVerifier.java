package com.xnacro.hazri.server.device;

import com.xnacro.hazri.core.crypto.ConstantTime;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.config.HazriProperties;
import org.bouncycastle.asn1.ASN1Boolean;
import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1Enumerated;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.ASN1Set;
import org.bouncycastle.asn1.ASN1TaggedObject;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.cert.CertPath;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * STRICT-mode hardware attestation verifier using X.509 PKIX validation and Bouncy Castle
 * ASN.1 parsing of Android Key Attestation extension OID {@code 1.3.6.1.4.1.11129.2.1.17} (§5.5).
 */
public class AndroidKeyAttestationVerifier implements DeviceAttestationVerifier {

    public static final String ATTESTATION_OID = "1.3.6.1.4.1.11129.2.1.17";

    private static final int SECURITY_LEVEL_SOFTWARE = 0;
    private static final int SECURITY_LEVEL_TEE = 1;
    private static final int SECURITY_LEVEL_STRONGBOX = 2;

    private static final int KM_PURPOSE_SIGN = 2;
    private static final int KM_ALGORITHM_EC = 3;
    private static final int KM_ORIGIN_GENERATED = 0;
    private static final int KM_VERIFIED_BOOT_VERIFIED = 0;
    private static final int HW_AUTH_PASSWORD = 1;
    private static final int HW_AUTH_BIOMETRIC = 2;

    private static final int TAG_PURPOSE = 1;
    private static final int TAG_ALGORITHM = 2;
    private static final int TAG_NO_AUTH_REQUIRED = 503;
    private static final int TAG_USER_AUTH_TYPE = 504;
    private static final int TAG_AUTH_TIMEOUT = 505;
    private static final int TAG_ORIGIN = 702;
    private static final int TAG_ROOT_OF_TRUST = 704;
    private static final int TAG_OS_PATCH_LEVEL = 706;
    private static final int TAG_ATTESTATION_APP_ID = 709;

    private final Set<TrustAnchor> trustAnchors;
    private final HazriProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AndroidKeyAttestationVerifier(
            Set<TrustAnchor> trustAnchors,
            HazriProperties properties,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.trustAnchors = Set.copyOf(trustAnchors);
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public int trustAnchorCount() {
        return trustAnchors.size();
    }

    @Override
    public AttestationResult verify(
            byte[] publicKeyDer,
            List<String> attestationChainBase64,
            String expectedNonce,
            boolean clientCredentialFallbackRequested
    ) {
        if (trustAnchors.isEmpty()) {
            return AttestationResult.failed("No attestation trust anchors configured");
        }
        if (publicKeyDer == null || publicKeyDer.length == 0) {
            return AttestationResult.failed("Missing public key");
        }
        if (attestationChainBase64 == null || attestationChainBase64.size() < 2) {
            return AttestationResult.failed("Attestation certificate chain must include at least leaf and CA");
        }

        List<String> allowedSignerDigests = normalizeHexList(properties.security().attestation().allowedSigningCertSha256());
        if (allowedSignerDigests.isEmpty()) {
            return AttestationResult.failed("Server signing-certificate allow-list is empty");
        }

        try {
            validateEcPublicKey(publicKeyDer);
            List<X509Certificate> certs = decodeCertificates(attestationChainBase64);
            Date evaluationDate = Date.from(clock.instant());
            for (X509Certificate cert : certs) {
                cert.checkValidity(evaluationDate);
            }

            X509Certificate leaf = certs.get(0);
            if (!Arrays.equals(leaf.getPublicKey().getEncoded(), publicKeyDer)) {
                return AttestationResult.failed("Leaf certificate public key does not match bound key");
            }

            validateCertificateChain(certs, evaluationDate);

            byte[] extBytes = leaf.getExtensionValue(ATTESTATION_OID);
            if (extBytes == null) {
                return AttestationResult.failed("Missing Android key attestation extension");
            }

            return inspectKeyDescription(extBytes, expectedNonce, allowedSignerDigests);
        } catch (GeneralSecurityException | IllegalArgumentException | IOException ex) {
            return AttestationResult.failed("Attestation verification failed: " + ex.getMessage());
        }
    }

    private AttestationResult inspectKeyDescription(
            byte[] extBytes,
            String expectedNonce,
            List<String> allowedSignerDigests
    ) throws IOException {
        ASN1OctetString outer = ASN1OctetString.getInstance(ASN1Primitive.fromByteArray(extBytes));
        ASN1Sequence keyDesc = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(outer.getOctets()));
        if (keyDesc.size() < 8) {
            return AttestationResult.failed("Malformed KeyDescription sequence");
        }

        int attLevel = ASN1Enumerated.getInstance(keyDesc.getObjectAt(1)).getValue().intValue();
        int kmLevel = ASN1Enumerated.getInstance(keyDesc.getObjectAt(3)).getValue().intValue();
        if (attLevel == SECURITY_LEVEL_SOFTWARE || kmLevel == SECURITY_LEVEL_SOFTWARE) {
            return AttestationResult.failed("Software-only key attestation rejected in STRICT mode");
        }
        if (attLevel != SECURITY_LEVEL_TEE && attLevel != SECURITY_LEVEL_STRONGBOX) {
            return AttestationResult.failed("Unsupported attestation security level: " + attLevel);
        }

        byte[] attestedChallenge = ASN1OctetString.getInstance(keyDesc.getObjectAt(4)).getOctets();
        byte[] expectedBytes = expectedNonce.getBytes(StandardCharsets.UTF_8);
        if (!ConstantTime.equals(expectedBytes, attestedChallenge)) {
            return AttestationResult.failed("Attestation challenge mismatch");
        }

        Map<Integer, ASN1Primitive> softwareTags = parseAuthorizationList(ASN1Sequence.getInstance(keyDesc.getObjectAt(6)));
        Map<Integer, ASN1Primitive> teeTags = parseAuthorizationList(ASN1Sequence.getInstance(keyDesc.getObjectAt(7)));

        if (!containsIntInSet(teeTags.get(TAG_PURPOSE), KM_PURPOSE_SIGN)) {
            return AttestationResult.failed("Attested key does not enforce SIGN purpose in hardware");
        }
        if (!equalsInt(teeTags.get(TAG_ALGORITHM), KM_ALGORITHM_EC)) {
            return AttestationResult.failed("Attested key algorithm is not EC");
        }
        if (!equalsInt(teeTags.get(TAG_ORIGIN), KM_ORIGIN_GENERATED)) {
            return AttestationResult.failed("Attested key origin is not device-generated");
        }

        if (teeTags.containsKey(TAG_NO_AUTH_REQUIRED) || softwareTags.containsKey(TAG_NO_AUTH_REQUIRED)) {
            return AttestationResult.failed("Key permits signing without user authentication");
        }
        if (teeTags.containsKey(TAG_AUTH_TIMEOUT)) {
            int timeout = ASN1Integer.getInstance(teeTags.get(TAG_AUTH_TIMEOUT)).getValue().intValue();
            if (timeout > 0) {
                return AttestationResult.failed("Key uses auth timeout instead of per-use biometric authentication");
            }
        }

        ASN1Primitive authTypeObj = teeTags.get(TAG_USER_AUTH_TYPE);
        if (authTypeObj == null) {
            return AttestationResult.failed("Hardware user authentication requirement missing");
        }
        int userAuthType = ASN1Integer.getInstance(authTypeObj).getValue().intValue();
        boolean biometricAllowed = (userAuthType & HW_AUTH_BIOMETRIC) != 0;
        boolean passwordAllowed = (userAuthType & HW_AUTH_PASSWORD) != 0;
        boolean strongBiometricRequired;
        boolean credentialFallbackUsed;
        if (biometricAllowed) {
            strongBiometricRequired = true;
            credentialFallbackUsed = false;
        } else if (passwordAllowed && properties.security().allowCredentialFallback()) {
            strongBiometricRequired = false;
            credentialFallbackUsed = true;
        } else {
            return AttestationResult.failed("Strong biometric user authentication is required");
        }

        ASN1Primitive rotObj = teeTags.get(TAG_ROOT_OF_TRUST);
        if (rotObj == null) {
            return AttestationResult.failed("Missing RootOfTrust in hardware-enforced list");
        }
        ASN1Sequence rot = ASN1Sequence.getInstance(rotObj);
        if (rot.size() < 3) {
            return AttestationResult.failed("Malformed RootOfTrust");
        }
        boolean deviceLocked = ASN1Boolean.getInstance(rot.getObjectAt(1)).isTrue();
        int verifiedBootState = ASN1Enumerated.getInstance(rot.getObjectAt(2)).getValue().intValue();
        if (!deviceLocked || verifiedBootState != KM_VERIFIED_BOOT_VERIFIED) {
            return AttestationResult.failed("Bootloader unlocked or verified boot state not VERIFIED");
        }

        ASN1Primitive appIdObj = softwareTags.getOrDefault(TAG_ATTESTATION_APP_ID, teeTags.get(TAG_ATTESTATION_APP_ID));
        if (appIdObj == null) {
            return AttestationResult.failed("Missing AttestationApplicationId");
        }
        if (!verifyApplicationId(appIdObj, allowedSignerDigests)) {
            return AttestationResult.failed("Application package or signing certificate digest not allow-listed");
        }

        boolean osPatchExpired = isOsPatchExpired(teeTags.getOrDefault(TAG_OS_PATCH_LEVEL, softwareTags.get(TAG_OS_PATCH_LEVEL)));

        String levelName = attLevel == SECURITY_LEVEL_STRONGBOX ? "STRONGBOX" : "TEE";
        String summaryJson = objectMapper.writeValueAsString(Map.of(
                "securityLevel", levelName,
                "deviceLocked", true,
                "verifiedBoot", "VERIFIED",
                "strongBiometric", strongBiometricRequired,
                "osPatchExpired", osPatchExpired
        ));
        return new AttestationResult(
                true,
                DeviceTrustLevel.HARDWARE,
                strongBiometricRequired,
                credentialFallbackUsed,
                osPatchExpired,
                summaryJson,
                null
        );
    }

    private boolean verifyApplicationId(ASN1Primitive appIdOctets, List<String> allowedSignerDigests) throws IOException {
        byte[] raw = ASN1OctetString.getInstance(appIdOctets).getOctets();
        ASN1Sequence appIdSeq = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(raw));
        if (appIdSeq.size() < 2) {
            return false;
        }
        String expectedPackage = properties.security().attestation().allowedPackageName();
        ASN1Set pkgInfos = ASN1Set.getInstance(appIdSeq.getObjectAt(0));
        boolean packageMatched = false;
        for (ASN1Encodable item : pkgInfos) {
            ASN1Sequence pkg = ASN1Sequence.getInstance(item);
            String pkgName = new String(ASN1OctetString.getInstance(pkg.getObjectAt(0)).getOctets(), StandardCharsets.UTF_8);
            if (expectedPackage.equals(pkgName)) {
                packageMatched = true;
                break;
            }
        }
        if (!packageMatched) {
            return false;
        }

        ASN1Set digests = ASN1Set.getInstance(appIdSeq.getObjectAt(1));
        for (ASN1Encodable item : digests) {
            byte[] digestBytes = ASN1OctetString.getInstance(item).getOctets();
            String hex = toUpperHex(digestBytes);
            if (allowedSignerDigests.contains(hex)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOsPatchExpired(ASN1Primitive patchObj) {
        if (patchObj == null) {
            return false;
        }
        int yyyymm = ASN1Integer.getInstance(patchObj).getValue().intValue();
        int year = yyyymm / 100;
        int month = yyyymm % 100;
        if (year < 2016 || month < 1 || month > 12) {
            return true;
        }
        YearMonth patchYm = YearMonth.of(year, month);
        YearMonth currentYm = YearMonth.from(clock.instant().atZone(ZoneOffset.UTC));
        long monthsOld = ChronoUnit.MONTHS.between(patchYm, currentYm);
        return monthsOld > properties.security().attestation().maxOsPatchAgeMonths();
    }

    private void validateCertificateChain(List<X509Certificate> certs, Date evaluationDate)
            throws GeneralSecurityException {
        List<X509Certificate> chainToValidate = certs;
        X509Certificate last = certs.get(certs.size() - 1);
        boolean lastIsAnchor = trustAnchors.stream()
                .anyMatch(anchor -> anchor.getTrustedCert() != null
                        && Arrays.equals(anchor.getTrustedCert().getPublicKey().getEncoded(),
                        last.getPublicKey().getEncoded())
                        && anchor.getTrustedCert().getSubjectX500Principal().equals(last.getSubjectX500Principal()));
        if (lastIsAnchor && certs.size() > 1) {
            chainToValidate = certs.subList(0, certs.size() - 1);
        }

        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        CertPath certPath = cf.generateCertPath(chainToValidate);
        PKIXParameters params = new PKIXParameters(trustAnchors);
        params.setRevocationEnabled(false);
        params.setDate(evaluationDate);
        CertPathValidator validator = CertPathValidator.getInstance("PKIX");
        validator.validate(certPath, params);
    }

    private static List<X509Certificate> decodeCertificates(List<String> chainBase64)
            throws GeneralSecurityException {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        List<X509Certificate> certs = new ArrayList<>(chainBase64.size());
        for (String b64 : chainBase64) {
            byte[] der = Base64.getDecoder().decode(b64);
            certs.add((X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der)));
        }
        return certs;
    }

    private static void validateEcPublicKey(byte[] publicKeyDer) throws GeneralSecurityException {
        KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(publicKeyDer));
    }

    private static Map<Integer, ASN1Primitive> parseAuthorizationList(ASN1Sequence seq) {
        Map<Integer, ASN1Primitive> map = new HashMap<>();
        for (ASN1Encodable item : seq) {
            if (item instanceof ASN1TaggedObject tagged) {
                map.put(tagged.getTagNo(), tagged.getExplicitBaseObject().toASN1Primitive());
            }
        }
        return map;
    }

    private static boolean containsIntInSet(ASN1Primitive obj, int target) {
        if (obj == null) {
            return false;
        }
        ASN1Set set = ASN1Set.getInstance(obj);
        for (ASN1Encodable item : set) {
            if (ASN1Integer.getInstance(item).getValue().intValue() == target) {
                return true;
            }
        }
        return false;
    }

    private static boolean equalsInt(ASN1Primitive obj, int target) {
        return obj != null && ASN1Integer.getInstance(obj).getValue().intValue() == target;
    }

    private static List<String> normalizeHexList(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        return raw.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.replace(":", "").trim().toUpperCase(Locale.ROOT))
                .toList();
    }

    private static String toUpperHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02X", b & 0xFF));
        }
        return sb.toString();
    }
}
