# Hazri

Hazri is a classroom attendance verification platform made of a pure-Java rules engine (`hazri-core`), a Spring Boot REST API (`hazri-server`), and a native Java Android app (`android/`). A teacher opens a class session and displays a rotating OTP; a student submits signed attendance evidence (GPS fixes, Wi-Fi scan, optional BLE beacon, and biometric unlock), and the server records an attendance decision or routes ambiguous indoor readings to manual teacher review.

The goal is to make proxy attendance harder than forwarding a 6-digit code over chat while keeping decision logic transparent, auditable, and isolated from framework code.

## Modules and stack

| Path | Role | Stack |
| --- | --- | --- |
| [`backend/hazri-core/`](backend/hazri-core/) | Zero-dependency verification rules, OTP strategy, ECDSA verification, geo/Wi-Fi math, rate limiter, CSV formula escaper, and `SimulationMain` | Java 21, JUnit 5, JaCoCo |
| [`backend/hazri-server/`](backend/hazri-server/) | REST API, Flyway migrations, audit hash chain, attestation verifier, CSV/XLSX/PDF exports, Swagger UI | Spring Boot 4.2.0, Spring Security 7, BouncyCastle 1.87, Apache POI 6.0.0, OpenPDF 3.0.7, springdoc-openapi 3.2.1 |
| [`android/`](android/) | Student and teacher UI, Keystore EC P-256 signing via `BiometricPrompt`, foreground location/Wi-Fi/BLE capture | Java 17 target, Android Gradle Plugin, OkHttp |

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) defines jobs for backend verification, `SimulationMain`, and Android unit tests + debug APK build. Both CI jobs currently fail: `Backend Build & Verify` trips `StartupGuardTest` because Google attestation `.pem` roots are intentionally absent (see below), and `Android Unit Tests & Debug APK` fails inside `android-actions/setup-android@v3` (`Warning: Failed to find package 'tools'`).

## Run locally

### Backend (seeded demo profile)

Requires JDK 21. From `backend/`:

```bash
./mvnw verify                # Windows: .\mvnw.cmd verify
java -jar hazri-server/target/hazri-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo
```

Open `http://localhost:8080/swagger-ui/index.html`. Seeded accounts, room coordinates, and the teacher/student walkthrough are in [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md).

Run the standalone adversarial scenario simulator from `backend/`:

```bash
./mvnw -B -pl hazri-core exec:java -Dexec.mainClass=com.xnacro.hazri.core.sim.SimulationMain
```

### Android client

From `android/`:

```bash
./gradlew testDebugUnitTest assembleDebug   # Windows: .\gradlew.bat testDebugUnitTest assembleDebug
```

Debug builds default to `http://10.0.2.2:8080/api/v1/` (emulator host loopback), overridable via `-PHAZRI_DEBUG_API_BASE_URL=...`. See [`docs/TESTING_ON_EMULATOR.md`](docs/TESTING_ON_EMULATOR.md) for physical-device routing.

## How it works

1. The client fetches a single-use server challenge bound to the student and class session.
2. When the student taps submit, the app collects foreground GPS samples, nearby Wi-Fi BSSIDs, and optional BLE advertisements, serializes the JSON payload once, and signs the exact UTF-8 bytes using an Android Keystore EC P-256 key gated by `BiometricPrompt`.
3. `hazri-server` verifies the ECDSA signature before trusting fields, hashes BSSIDs with `HAZRI_HASH_PEPPER`, and runs the layered rules in `hazri-core` (device binding, replay/challenge check, dwell timing, OTP check with lockout, mock-location and velocity checks, geofence median, Wi-Fi/BLE room proof, and shared-IP cluster detection).
4. Results are `PRESENT`, `LATE`, `PENDING_REVIEW`, or `REJECTED`. Student responses omit room coordinates, radii, distance math, and numeric thresholds; teachers review concise reason chips and can override with a mandatory written reason logged in a SHA-256 hash-chained `audit_log`.

## Limitations

- **`STRICT` / `prod` attestation fails closed by default:** `backend/hazri-server/src/main/resources/attestation/roots/` ships only a `README.txt` with refresh instructions — no Google Hardware Attestation `.pem` root certificates are committed. Production boot intentionally rejects startup until those roots and non-default secrets are supplied (`StartupGuardTest.prodProfileStartsCleanlyWithStrictVerifierAndRealConfig` also errors with `SECURITY VIOLATION: No attestation root certificates loaded in prod` for this reason).
- **No Play Integrity verification:** No Google Play Console credentials are bundled; client integrity flags are advisory only.
- **Emulator radio gaps:** Standard Android emulators lack physical Wi-Fi AP diversity and BLE scanning/advertising radios, so `BleScanner` degrades to `UNAVAILABLE`.
- **Physical and indoor limits:** Concrete classrooms cause GPS multipath (mapped to `PENDING_REVIEW` rather than auto-reject), and remote cryptography cannot prevent a classmate inside the room from physically holding a second unlocked phone.
- **Notification stubs:** Outbound notification gateways are feature-flagged off by default.
- **Release API URL:** [`android/gradle.properties`](android/gradle.properties) points `HAZRI_RELEASE_API_BASE_URL` at a Vercel deployment URL (`https://hazri-attendance-eight.vercel.app/api/v1/`); override it when deploying your own backend.
- **Licensing:** A license has not been selected for this repository yet.

## Docs

- [Architecture](docs/ARCHITECTURE.md) · [API Reference](docs/API.md) · [Decisions](docs/DECISIONS.md)
- [Threat Model](docs/THREAT_MODEL.md) · [Security Checklist](docs/SECURITY_CHECKLIST.md) · [Security Limits](docs/SECURITY_LIMITS.md) · [Privacy](docs/PRIVACY.md)
- [Deployment](docs/DEPLOYMENT.md) · [Demo Script](docs/DEMO_SCRIPT.md) · [OOP Concepts](docs/OOP_CONCEPTS.md) · [Viva Q&A](docs/VIVA_QA.md)
