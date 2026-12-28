# Hazri — Engineering Viva Questions & Answers

Curated reference answers grounded directly in Hazri's implementation across `backend/hazri-core`, `backend/hazri-server`, and `android/`.

---

## Architecture & OOP Design

1. **Why is `hazri-core` separated from `hazri-server` as a zero-dependency Java 21 module?**
   - **Answer:** Isolating all anti-proxy math (`VerificationPipeline`, `OtpStrategy`, `GeoMath`, `WifiSimilarity`, `BunkCalculator`, `CsvEscaper`, `SlidingWindowRateLimiter`) from Spring Boot, JPA, and HTTP libraries makes the core rules deterministic, trivially unit-testable in milliseconds with injected `Clock`/`Instant`, portable to a standalone CLI (`SimulationMain`), and auditable without framework magic.

2. **How do you apply Strategy Pattern in Hazri?**
   - **Answer:** `OtpStrategy` (`RotatingOtpStrategy`, `StaticOtpStrategy` via `OtpStrategyFactory`) and `RoomProofProvider` (`BleRoomProofProvider`, `WifiRoomProofProvider`) allow `OtpRule` and `RoomProofRule` to validate classroom proofs identically through interfaces while swapping behavior by session configuration.

3. **How is the Decorator Pattern used in attendance processing?**
   - **Answer:** `AttendanceOperations` defines `issueChallenge`, `submitAttendance`, `reviewPending`, `overrideAttendance`, etc. `StandardAttendanceService` implements the transactional logic, while `AuditedAttendanceService` (`@Primary`) wraps it as a Decorator to write `AuditLog` entries on every submission, OTP lockout, flagged review, or manual teacher decision.

4. **How does `AbstractVerificationRule` demonstrate the Template Method Pattern?**
   - **Answer:** Its `final RuleOutcome evaluate(...)` checks `isApplicable(...)`, delegates to `protected abstract doEvaluate(...)`, and uses Java 21 pattern matching over the sealed `RuleOutcome` (`Pass`, `SoftFail`, `HardFail`) to automatically append evidence notes to `PipelineState`.

5. **Why did you use JPA `SINGLE_TABLE` inheritance for `User` -> `Student`, `Teacher`, `Admin`?**
   - **Answer:** All roles share authentication fields (`email`, `passwordHash`, `failedLogins`, `lockedUntil`, `status`), login throttling, and `AuditLog` foreign keys to `users(id)`. `SINGLE_TABLE` with discriminator `role` avoids multi-table joins on every JWT/auth lookup while preserving polymorphic `user.role()` behavior.

6. **How are OOP encapsulation and immutability used in `hazri-core`?**
   - **Answer:** Inputs and outputs of `VerificationPipeline` use immutable Java `record` types (`VerificationContext`, `VerificationDecision`, `LocationSample`, `GeoPoint`, `RiskScore`), while intermediate evaluation state is confined inside `PipelineState`.

7. **Why manual Dependency Injection (`AppContainer`) on Android instead of Hilt/Dagger?**
   - **Answer:** Pure Java 17 (`enableKotlin = false`) works cleanly with explicit constructor wiring in `AppContainer` initialized once in `HazriApp`. Every dependency (`TokenStore`, `KeystoreManager`, `AuthRepository`, `StudentRepository`, `TeacherRepository`, `LocationCollector`, `BleScanner`, `BleAdvertiser`) is directly visible in one file for clear debugging and viva explanation.

---

## Anti-Proxy & Verification Pipeline

8. **Walk through all 10 verification layers in order.**
   - **Answer:** `VerificationPipeline` evaluates: (1) `ChallengeRule` (server nonce exists, unused, unexpired, bound to student/session), (2) `SessionWindowRule` (`OPEN` state & active deadline), (3) `OtpRule` (valid code within wrong-attempt limit), (4) `DeviceAndSignatureRule` (`ACTIVE` bound device + ECDSA-SHA256 signature over canonical payload verified against stored public key), (5) `BiometricRule` (Hardware/StrongBox/TEE or gated fallback proof), (6) `GpsLocationRule` (sample freshness `<= 15s`, accuracy filtering `<= 50m`, median geofence distance vs room radius + capped accuracy margin), (7) `LocationSpoofRule` (Android mock location detection & impossible travel speed vs last attempt), (8) `RoomProofRule` (`BleRoomProofProvider` rolling HMAC payload or `WifiRoomProofProvider` hashed BSSID Jaccard similarity), (9) `DwellTimingRule` (`submittedAt - challengeIssuedAt >= 2000ms`), plus soft signals (`SharedIpClusterRule`, `DevOptionsRule`, `OsPatchRule`, `RecentRejectionsRule`).

9. **What is the difference between a `HardFail` and a `SoftFail`?**
   - **Answer:** A `HardFail` immediately stops acceptance and sets outcome `REJECTED` (e.g., invalid signature, expired challenge, mock location, outside `hardRejectRadiusM`, `OTP_LOCKED`). A `SoftFail` adds weighted points to `RiskScore`; `< 40` accepts as `PRESENT`/`LATE`, `40..99` triggers `PENDING_REVIEW` (`NEEDS_TEACHER_REVIEW`), and `>= 100` auto-rejects (`RISK_TOO_HIGH`).

10. **How does the Challenge-Response protocol stop replay attacks?**
    - **Answer:** Before signing, the app calls `POST /api/v1/sessions/{id}/challenge`. The server mints a single-use random `nonce` tied to `(sessionId, studentId)` with a short TTL (`60s`), and rejects re-submission (`ChallengeRule`) once marked consumed (`Challenge` entity).

11. **Why must the student wait at least 2.0 seconds before submitting?**
    - **Answer:** `DwellTimingRule` (`minDwellMillis = 2000`) rejects/flags scripted automated bursts that fire immediately after requesting a challenge before genuine sensor sampling (`LocationCollector` + `BleScanner` + `BiometricPrompt`) could complete.

12. **How does `GpsLocationRule` avoid accepting one wild GPS jump or rejecting noisy indoor GPS?**
    - **Answer:** It collects >=3 fresh samples (`<= 15s` old), discards samples with `accuracyM > 50m`, computes the coordinate median (`GeoMath.medianPoint`) and median accuracy, and compares Haversine distance against `roomRadius + min(medianAccuracy, accuracyCapM)`. Inside `hardRejectRadiusM` but slightly past margin produces soft risk; beyond `hardRejectRadiusM` (`120m`) causes a hard reject.

13. **How does `RoomProofRule` prove two phones are physically in the same classroom without leaking router identities?**
    - **Answer:** Two ways: (a) Teacher's phone acts as a BLE GATT/Advertising peripheral broadcasting an HMAC-SHA256 rolling token derived from the session's `bleSecret` and 30s time step (`BleTokenGenerator`), verified offline/server-side (`BleRoomProofProvider`); (b) Android hashes scanned Wi-Fi BSSIDs and computes overlap against room baseline hashes via weighted/Jaccard `WifiSimilarity` (`passSimilarity >= 0.35`, `failSimilarity < 0.15`).

14. **Why is `SharedIpClusterRule` a soft risk (+20) and not a hard rejection?**
    - **Answer:** On college campuses, dozens of legitimate students share one NAT gateway or Wi-Fi subnet public IP (`X-Forwarded-For` / remote address). Hard-blocking shared IPs would break real classrooms, so IP clustering contributes moderate suspicion unless corroborated by weak GPS/room proof or high cluster anomalies.

15. **How does Hazri treat a `STATIC` OTP vs a `ROTATING` OTP?**
    - **Answer:** `SessionSecurityEvaluator` computes the security meter (`HIGH`, `MEDIUM`, `LOW`). `STATIC` OTP avoids 15-60s projector sync stress on poor networks, so `StaticOtpStrategy` accepts it cleanly while flagging `LOW` security if paired with a weak GPS anchor. `ROTATING` OTP (`RotatingOtpStrategy`) changes every 15/30/60s and accepts current + previous slot tolerance (`acceptPreviousSteps = 1`) for display latency.

---

## Cryptography, Keystore & Attestation

16. **How are device keys created and protected on Android?**
    - **Answer:** `KeystoreManager` generates an EC P-256 (`KeyProperties.EC_ALGORITHM_P256` / `secp256r1`) keypair inside `AndroidKeyStore` with `PURPOSE_SIGN`, `DIGEST_SHA256`, `setUserAuthenticationRequired(true)`, and `setAttestationChallenge(nonce)` when requested during binding (`AttestationHelper`). On compatible hardware devices it targets StrongBox (`setIsStrongBoxBacked(true)`) with TEE fallback.

17. **What prevents an app script from reading the Keystore private key and sending it to a friend?**
    - **Answer:** Private keys generated inside Android Keystore TEE/StrongBox are non-exportable; raw key bytes never enter Dalvik/ART heap memory. Even when signed with `BiometricPrompt.CryptoObject`, the cryptographic operation runs inside hardware after user authentication (`AUTH_BIOMETRIC_STRONG` in prod; optional `DEVICE_CREDENTIAL` only in explicit `DEMO` fallback).

18. **How does `AndroidKeyAttestationVerifier` (`STRICT` mode) validate a phone binding?**
    - **Answer:** It checks the base64 DER X.509 certificate chain up to pinned Google Hardware Attestation & Remote Key Provisioning root CAs (`attestation/roots/*.pem`), validates signatures and time validity, parses Bouncy Castle ASN.1 extension OID `1.3.6.1.4.1.11129.2.1.17`, verifies the server-issued `attestationChallenge` equals the nonce, asserts `verifiedBootState == Verified` (locked bootloader), enforces `securityLevel` (TEE/StrongBox), checks `attestationApplicationId` matches `com.xnacro.hazri` and its signing certificate SHA-256 digest, and requires hardware-backed `userAuthType` + OS patch recency (`maxOsPatchAgeMonths`).

19. **How does `DEMO` mode differ from `STRICT` mode, and how do you stop `DEMO` mode from accidentally running in production?**
    - **Answer:** `DevAttestationVerifier` only loads when `hazri.security.mode=DEMO` and checks EC public key validity + challenge binding without requiring hardware root certs (supporting headless emulators). `StartupSecurityGuard` (`@PostConstruct` / `ApplicationReadyEvent`) refuses startup (`IllegalStateException`) if profile `prod` uses `DEMO`, enables `allowCredentialFallback`, leaves default secrets, or has empty attestation signing digests / trust anchors.

20. **Why sign canonical envelopes instead of trusting raw JSON timestamps?**
    - **Answer:** `SignedEnvelopeBuilder` binds `challengeId|sessionId|studentId|nonce|timestamp|otp|lat|lng|roomProofHash` in canonical form and signs with ECDSA-SHA256 using `Signature.getInstance("SHA256withECDSA")`. Changing any field (OTP, coordinates, or timestamp) invalidates the DER signature verified by `SignatureVerifier`. Note: floating point formatting is normalized carefully (matching `SignedEnvelopeVectorTest`).

21. **How are passwords, activation codes, refresh tokens, and Wi-Fi BSSIDs stored in the database?**
    - **Answer:**
    - Passwords & activation codes: `BCrypt` (`PasswordEncoder`).
    - Refresh tokens: opaque 256-bit random tokens stored hashed with SHA-256 + `hazri.security.secrets.hash-pepper` (`hashPepper`) and rotated on every `/auth/refresh` (with theft/reuse revocation).
    - Session OTP/BLE secrets: encrypted at rest with AES-256-GCM (`CryptoService`) using `HAZRI_CRYPTO_MASTER_KEY`.
    - Wi-Fi BSSIDs: salted/peppered cryptographic digests (`Sha256`) so raw college AP MAC addresses are not leaked in SQL dumps.

22. **Why does `Present Mode` use `WindowManager.LayoutParams.FLAG_SECURE`?**
    - **Answer:** Prevents on-device screenshots and screen recording of the teacher's live rotating OTP/BLE screen while displayed (`LiveSessionMonitorFragment`), reducing casual photo/screencast relay within the limits documented in `SECURITY_LIMITS.md` (physical camera photos of a projector still motivate tight 15-30s OTP rotation + GPS/room proof).

---

## Backend, Database & Domain Math

23. **How do you guarantee a student cannot mark attendance twice for the same session even under concurrent requests?**
    - **Answer:** `attendance_records` enforces a database-level `UNIQUE (session_id, student_id)` constraint in Flyway (`V1__init.sql`), paired with server-side idempotent checks before final commit.

24. **How does `BunkCalculator` work mathematically?**
    - **Answer:** Given `attended = A`, `held = T`, and target percentage `P` (default `75`):
    - **Safe to miss:** `floor((100 * A - P * T) / P)` when `100 * A >= P * T`.
    - **Must attend consecutively to recover:** `ceil((P * T - 100 * A) / (100 - P))` when `100 * A < P * T` and `P < 100`. For `P == 100` after a miss (`A < T`), recovery to 100% is mathematically impossible and returns `recoverable = false`.

25. **Why does `Pending Review` NOT count toward attendance percentage in `BunkCalculator`?**
    - **Answer:** Only `PRESENT` and `LATE` statuses count toward `attended`. Flagged submissions (`PENDING_REVIEW`) remain excluded until a teacher manually approves (`PRESENT`/`LATE`) or rejects (`REJECTED`), preventing proxy abuse via risk-threshold gaming.

26. **How is live teacher polling kept efficient without WebSockets?**
    - **Answer:** `GET /api/v1/sessions/{id}/live` sets HTTP `ETag` (`If-None-Match` -> `304 Not Modified`) and polls every 3 seconds when active, avoiding redundant JSON parsing and UI re-renders when counts have not changed.

27. **How are reports protected against Excel/Calc CSV formula injection?**
    - **Answer:** `CsvEscaper.escape(...)` checks if a trimmed/raw cell starts with `=`, `+`, `-`, `@`, `\t`, or `\r` and prefixes an apostrophe `'` before standard RFC-4180 quoting. `XlsxReportExporter` writes typed strings/numbers directly via Apache POI 6.0.0 (`setCellValue`), and `PdfReportExporter` renders formatted tables via OpenPDF 3.0.7.

28. **How is `SlidingWindowRateLimiter` implemented and why not rely only on an external gateway?**
    - **Answer:** Implemented in `hazri-core` using per-key `Deque<Instant>` windows protected cleanly and wired in `SlidingWindowRateLimiterFilter` (`hazri-server`) for login/IP (`10/min`), challenge/user (`6/min`), and attendance/user (`6/min`). Keeping it inside the app guarantees protection even behind a bare TLS terminator on campus LAN.

29. **How does Flyway handle dev/test vs production schemas?**
    - **Answer:** `V1__init.sql` and `V2__device_challenges.sql` target portable SQL running identically on H2 (PostgreSQL compatibility mode in `dev`/`demo`/tests) and PostgreSQL 16 (`prod`/Docker Compose), ensuring production migrations are tested in CI.

30. **What happens to raw student GPS data over time?**
    - **Answer:** `ScheduledMaintenanceJobs` runs daily (`hazri.privacy.raw-location-retention-days = 30`), purging old `attempt_location_samples` while retaining immutable attendance verdicts and aggregate `distanceM`/`accuracyM` audit summaries.

---

## Android Client, UX & Operational Limits

31. **How are permissions handled gracefully without nagging on launch?**
    - **Answer:** Just-in-time permission rationale and launchers appear inside `MarkAttendanceFragment` and `RoomCalibrationFragment`. Students can inspect timetable, courses, attendance history, and `BunkCalculator` completely without granting GPS/Bluetooth.

32. **What happens if a student loses or breaks their phone mid-semester?**
    - **Answer:** Binding a second hardware key creates a `PENDING` device binding (`DeviceService`). Their old active key remains/is displaced only upon teacher review in `DeviceApprovalsFragment`, preventing silent account takeover via stolen password.

33. **Can an offline attacker fake `isFromMockProvider` or tamper with the APK?**
    - **Answer:** Client-side `IntegrityChecker` / `isMock()` are defense-in-depth signals only — a rooted device can patch client code. Hazri does not trust the APK alone: `STRICT` mode enforces Google Play/Android Key Attestation checking `verifiedBootState == Verified`, hardware Keystore backing, and signing-cert SHA-256 pinning directly on the server.

34. **Why must `LocationCollector` gather multiple samples and accept both Fused and `LocationManager` fixes?**
    - **Answer:** First cached `getLastLocation()` on a cold device or emulator can be stale (`> 15s`) or missing; collecting `minSamples = 3` fresh fixes within `5s` (`FusedLocationProviderClient` + `GPS_PROVIDER`) gives a stable median coordinate (`GeoMath.medianPoint`) across noisy indoor reflections.

35. **How does Hazri protect student privacy from curious faculty or DB leaks?**
    - **Answer:** Teachers never see raw lat/lng lists in monitor UI or exports (only coarse status, risk score, reason chips, and distance/meter summaries); Wi-Fi BSSIDs are hashed with server pepper; raw coordinate samples expire after 30 days.

36. **Why does Android use `BiometricPrompt` `CryptoObject` rather than just a boolean `onAuthenticationSucceeded`?**
    - **Answer:** A plain boolean callback can be hooked cleanly with Frida on rooted phones. Binding `Signature` inside `BiometricPrompt.CryptoObject` makes the Android Keystore TEE refuse to sign unless the hardware gatekeeper/biometric sensor unlocked the key for that exact operation.

37. **How does localization (`EN / हिन्दी`) work without restarting the whole app process manually?**
    - **Answer:** `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))` switches between `values/strings.xml` and `values-hi/strings.xml` seamlessly using AndroidX per-app language APIs while persisting preference in `TokenStore`.

38. **What security limits still exist even in `STRICT` mode?**
    - **Answer:** As explicitly documented in `docs/SECURITY_LIMITS.md`: a determined student physically handing their unlocked phone to a friend in class cannot be stopped by remote cryptography (mitigated socially by `BiometricPrompt` per mark + one-phone-per-student binding); two phones glued together with a live screen-cast cannot easily defeat Bluetooth/Wi-Fi proximity unless teacher uses short 15s OTPs + visual headcount; root certs and Play integrity depend on Google root feeds.

39. **How is the production Docker container hardened?**
    - **Answer:** `backend/hazri-server/Dockerfile` uses a multi-stage build (Maven compile stage -> slim Eclipse Temurin 21 JRE runtime), runs under an unprivileged non-root `hazri` user, and never copies `.env`, H2 databases, or dev credentials into the final image.

40. **How was end-to-end verification performed?**
    - **Answer:** Verified at three tiers: (1) `hazri-core` JUnit 5 suite (8 test classes covering crypto, OTP, geo, Wi-Fi, CSV escaping, rate limiting, bunk calculator, and Appendix D pipeline scenarios) plus the deterministic `SimulationMain` runner; (2) `hazri-server` MockMvc + H2 Spring Boot tests (13 test classes plus `TestSupport`, covering auth/RBAC, anti-proxy rules, rate limits, exports, feature flags, and startup security guards); (3) local Android emulator workflow against the `demo` profile server covering activation, Keystore binding, Present Mode, `FLAG_SECURE`, attendance marking, and manual approval, alongside Docker Compose PostgreSQL configuration.
