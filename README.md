# Hazri

A teacher opens a session. Students enter a rotating code and sign their attendance evidence on Android. Hazri checks timing, location, nearby radios and device identity. A teacher can review an ambiguous indoor reading and record a reason for the final decision.

[Demo walkthrough](docs/DEMO_SCRIPT.md) · [API](docs/API.md) · [Architecture](docs/ARCHITECTURE.md) · [Builds](https://github.com/aquasimp/hazri/actions/workflows/ci.yml)

**Start with the demo profile** and a local emulator. The production profile requires separately provisioned trust anchors and secrets.

## Modules and stack

| Path | Role | Stack |
| --- | --- | --- |
| [`backend/hazri-core/`](backend/hazri-core/) | Zero-dependency verification rules, OTP strategy, ECDSA verification, geo/Wi-Fi math, rate limiter, CSV formula escaper, and `SimulationMain` | Java 21, JUnit 5, JaCoCo |
| [`backend/hazri-server/`](backend/hazri-server/) | REST API, Flyway migrations, audit hash chain, attestation verifier, CSV/XLSX/PDF exports, Swagger UI | Spring Boot 4.2.0, Spring Security 7, BouncyCastle 1.87, Apache POI 6.0.0, OpenPDF 3.0.7, springdoc-openapi 3.2.1 |
| [`android/`](android/) | Student and teacher UI, Keystore EC P-256 signing via `BiometricPrompt`, foreground location/Wi-Fi/BLE capture | Java 17 target, Android Gradle Plugin, OkHttp |

[The build](.github/workflows/ci.yml) runs Maven verification, the attendance simulator, Android unit tests and a debug APK build. The [startup tests](backend/hazri-server/src/test/java/com/xnacro/hazri/server/StartupGuardTest.java) generate a temporary test certificate and check that production refuses to start with an empty trust directory.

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

Use JDK 21 and Android SDK Platform 37. From `android/`:

```bash
./gradlew testDebugUnitTest assembleDebug   # Windows: .\gradlew.bat testDebugUnitTest assembleDebug
```

Debug builds default to `http://10.0.2.2:8080/api/v1/` (emulator host loopback), overridable via `-PHAZRI_DEBUG_API_BASE_URL=...`. See [`docs/TESTING_ON_EMULATOR.md`](docs/TESTING_ON_EMULATOR.md) for physical-device routing.

## How it works

1. The client fetches a single-use server challenge bound to the student and class session.
2. When the student taps submit, the app collects foreground GPS samples, nearby Wi-Fi BSSIDs, and optional BLE advertisements, serializes the JSON payload once, and signs the exact UTF-8 bytes using an Android Keystore EC P-256 key gated by `BiometricPrompt`.
3. `hazri-server` verifies the ECDSA signature before trusting fields, hashes BSSIDs with `HAZRI_HASH_PEPPER`, and runs the layered rules in `hazri-core` (device binding, replay/challenge check, dwell timing, OTP check with lockout, mock-location and velocity checks, geofence median, Wi-Fi/BLE room proof, and shared-IP cluster detection).
4. Results are `PRESENT`, `LATE`, `PENDING_REVIEW`, or `REJECTED`. Student responses omit room coordinates, radii, distance math, and numeric thresholds; teachers review concise reason chips and can override with a mandatory written reason logged in a SHA-256 hash-chained `audit_log`.

## Deployment boundaries

- **Production startup** requires your own secrets, allowed signing certificates and genuine hardware attestation roots. Follow the [root provisioning instructions](backend/hazri-server/src/main/resources/attestation/roots/README.txt) and [deployment guide](docs/DEPLOYMENT.md). Test roots are ephemeral and never packaged.
- Set `HAZRI_RELEASE_API_BASE_URL` for your backend before building a release. Outbound notification gateways default to off.
- Play Integrity checks are absent. A signed submission can still come from a phone lent to a classmate. Emulators also lack realistic radio coverage. See the [threat model](docs/THREAT_MODEL.md) before any classroom pilot.

## Docs

- [Architecture](docs/ARCHITECTURE.md) · [API Reference](docs/API.md) · [Decisions](docs/DECISIONS.md)
- [Threat Model](docs/THREAT_MODEL.md) · [Security Checklist](docs/SECURITY_CHECKLIST.md) · [Security Limits](docs/SECURITY_LIMITS.md) · [Privacy](docs/PRIVACY.md)
- [Deployment](docs/DEPLOYMENT.md) · [Demo Script](docs/DEMO_SCRIPT.md) · [OOP Concepts](docs/OOP_CONCEPTS.md) · [Viva Q&A](docs/VIVA_QA.md)

[Apache-2.0 license](LICENSE)
