# HAZRI — Proxy-Proof Classroom Attendance System (Java)

> **हाज़िरी (Hazri)** is a defense-in-depth, multi-class college attendance platform built in Java with an **Android client**, a **Spring Boot backend** (the single source of truth), and a **zero-dependency pure-Java verification core** with an adversarial console simulator.

---

## Security Stance (Honest by Design)

No attendance system is "unhackable". **Hazri** raises the cost of proxy attendance through layered verification:

- **Never trust the client:** every verification rule and risk calculation runs exclusively on the server.
- **No single signal decides:** attendance requires **knowledge** (rotating OTP) + **place** (GPS geofence + room-level BLE beacon / Wi-Fi fingerprint) + **device** (hardware-attested EC P-256 key) + **person** (per-use `BiometricPrompt` CryptoObject) + **time** (single-use 60 s server challenge).
- **Anti-relay sensing:** a typed OTP can be forwarded on WhatsApp, whereas environment signals sensed directly by the app (BLE beacon tokens, Wi-Fi BSSID fingerprints, GPS samples) cannot be typed by a human — only forged by a modified app or specialized radio hardware, which hardware key attestation is designed to detect.
- **Human in the loop & tamper-evident audit:** borderline attempts (`40 ≤ risk < 100`) are queued as `PENDING_REVIEW` for the teacher, manual overrides require a mandatory reason, and all security events enter a SHA-256 hash-chained append-only audit log.

---

## Architecture at a Glance

- `backend/hazri-core`: Pure Java 21 domain & verification engine (`VerificationPipeline`, `OtpStrategy`, `GeoMath`, `WifiSimilarity`, `SlidingWindowRateLimiter`, `BunkCalculator`, `CsvEscaper`, `SimulationMain`). Zero Spring/JPA/Android dependencies.
- `backend/hazri-server`: Spring Boot 4.2.0 REST API (`/api/v1`), Flyway schema (`H2` for dev/test, `PostgreSQL 16` for prod), Nimbus JWT + rotating refresh tokens, Android Key Attestation verifier (`STRICT` vs guarded `DEMO`), CSV/XLSX/PDF exports, scheduled cleanup jobs.
- `android/`: Pure Java 17 Android app (`com.xnacro.hazri`, `minSdk 26`, Material 3, ViewBinding, Navigation Component, MVVM + manual `AppContainer`) for both **Student** and **Teacher** roles.
- `docs/`: Architecture diagrams, threat model, security limits, ASVS-lite checklist, OOP mapping, viva Q&A, demo script, deployment guide, and privacy note.

---

## Live Deployment (Vercel + Neon Postgres + Vercel Blob)

- **Web Portal & API Base URL:** https://hazri-attendance-eight.vercel.app (API: `https://hazri-attendance-eight.vercel.app/api/v1/`)
- **Android APK Download (Vercel Blob CDN):** https://7lb26ilimf9nuh7c.public.blob.vercel-storage.com/hazri-demo-0.1.0.apk (`9,571,991` bytes, pre-configured for the live Vercel API)
- **Swagger UI (`demo` profile):** https://hazri-attendance-eight.vercel.app/swagger-ui/index.html
- **Deployment Metadata:** https://hazri-attendance-eight.vercel.app/api/v1/public/meta

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md#8-deploying-to-vercel-container-runtime--neon-postgres--vercel-blob-apk) for environment variables and rebuild instructions.

---

## 5-Minute Quick Start

### 1. Run Backend Build, Unit Tests & JaCoCo Gate
```powershell
cd backend
.\mvnw.cmd verify
```
```bash
cd backend
./mvnw verify
```

### 2. Run Appendix D Console Simulator (19 Adversarial Scenarios)
```powershell
backend\mvnw.cmd -f backend\pom.xml -pl hazri-core test-compile exec:java "-Dexec.mainClass=com.xnacro.hazri.core.sim.SimulationMain"
```

### 3. Run Spring Boot Server (`demo` Profile on Port `8080`)
```powershell
backend\mvnw.cmd -f backend\pom.xml -pl hazri-server -am package -DskipTests
java -jar backend\hazri-server\target\hazri-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo
```
*(Or via Docker Compose + PostgreSQL 16: `docker compose up -d --build` -> check `http://localhost:8080/actuator/health`.)*

### 4. Android Build & Unit Tests
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```
```bash
cd android
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

---

## Demo Credentials (`--spring.profiles.active=demo`)

| Role | Identifier | Password / Code | Notes |
| :--- | :--- | :--- | :--- |
| **Admin** | `admin@hazri.edu.in` | `Admin@Hazri2026!` | Admin governance |
| **Teacher (Owner)** | `anita.sharma@hazri.edu.in` | `Teacher@Hazri2026!` | Owns `CS102` + room `LH-204` |
| **Teacher (Co-Teacher)** | `rajesh.verma@hazri.edu.in` | `Teacher@Hazri2026!` | Co-teacher on `CS102` |
| **Student 1..29** | `26CSE001` .. `26CSE029` | Activation code `HAZR0001` .. `HAZR0029` | `26CSE001` starts at `2/3` (`66.7%`) |

*(See [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md) for the live step-by-step walkthrough and [`docs/TESTING_ON_EMULATOR.md`](docs/TESTING_ON_EMULATOR.md) for emulator GPS/PIN setup.)*

---

## Documentation Index

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — System boundaries, verification flow & domain schema
- [`docs/THREAT_MODEL.md`](docs/THREAT_MODEL.md) — Proxy & spoofing threat taxonomy and mitigations
- [`docs/SECURITY_LIMITS.md`](docs/SECURITY_LIMITS.md) — Honest physical/OS boundaries & `DEMO` vs `STRICT`
- [`docs/SECURITY_CHECKLIST.md`](docs/SECURITY_CHECKLIST.md) — ASVS-style security control audit
- [`docs/OOP_CONCEPTS.md`](docs/OOP_CONCEPTS.md) — Java OOP pillars and GoF design patterns mapped to classes
- [`docs/VIVA_QA.md`](docs/VIVA_QA.md) — 40 engineering viva questions & reference answers
- [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md) — Live demo walkthrough & commands
- [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) — Campus reverse-proxy TLS, signing pinning & Docker prod setup
- [`docs/TESTING_ON_EMULATOR.md`](docs/TESTING_ON_EMULATOR.md) — Android emulator vs hardware parity guide
- [`docs/PRIVACY.md`](docs/PRIVACY.md) — Minimal data collection, BSSID peppering & 30-day GPS purge
- [`docs/API.md`](docs/API.md) & [`docs/openapi.json`](docs/openapi.json) — REST `/api/v1` specification
- [`docs/DECISIONS.md`](docs/DECISIONS.md) — Architecture Decision Records (`D-001`–`D-009`)

---

## Implementation Status (§14 & §15)

| Area | Priority | Status | Notes |
|---|---|---|---|
| Repo scaffold, build pipeline & CI | `[MUST]` | Done (Phase 0) | Maven multi-module + Android Gradle + GH Actions |
| Core verification engine & `SimulationMain` | `[MUST]` | Done (Phase 1) | Pure Java 21, >=85% JaCoCo gate, 19/19 Appendix D PASS |
| Backend auth, RBAC, courses, rooms, sessions, audit chain | `[MUST]` | Done (Phase 2) | Flyway + Spring Security + Nimbus JWT + MockMvc tests |
| Attendance flow, Key Attestation (`STRICT`/`DEMO`), live monitor | `[MUST]` | Done (Phase 3) | Bouncy Castle OID `1.3.6.1.4.1.11129.2.1.17`, rate limit, startup guard |
| CSV export, scheduled retention/auto-close, seed data, Docker | `[MUST]` | Done (Phase 4) | Formula-injection safe CSV, Postgres 16 + Docker verified |
| Android auth & Keystore device binding (Phase 5) | `[MUST]` | Done (Phase 5) | Material 3 + Retrofit/OkHttp + Keystore EC P-256 + JVM unit tests |
| Android Student flow (mark attendance, sensing, bunk math) | `[MUST]` | Done (Phase 6) | GPS/Wi-Fi/BLE sensing, FLAG_SECURE, BiometricPrompt, BunkMath |
| Android Teacher flow (start, security meter, present, monitor, review) | `[MUST]` | Done (Phase 7) | BLE advertiser + ETag 3s polling + CSV/XLSX/PDF FileProvider export |
| XLSX + PDF exports, timetable, room calibration | `[SHOULD]` | Done (Phase 7–8) | Apache POI 6.0.0 + OpenPDF 3.0.7 + Today/Weekly Timetable & Room Calibration UI |
| Hindi (`values-hi`), dark mode, accessibility, full docs (`VIVA_QA`, etc.) | `[SHOULD]` | Done (Phase 8) | Full Hindi `values-hi`, night theme, pull-to-refresh, all 11 docs + OpenAPI |
| Optional extras (TOTP 2FA, QR OTP, projector mode, notifications) | `[COULD]` | Done (Phase 9) | Feature-flagged (`hazri.features.*` all `false` by default): Co-teachers, `NotificationGateway`, QR OTP payload, `/present/{id}` display token, Teacher TOTP 2FA |
| Cloud deployment (Vercel Container + Neon + Blob APK) | `Deploy` | Done (Live) | Spring Boot container on `hazri-attendance-eight.vercel.app`, Neon Postgres, public APK hosted via Vercel Blob |
