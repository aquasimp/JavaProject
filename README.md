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

## 5-Minute Quick Start

> Current stage: **Phase 0 scaffold**. Full quick-start commands and demo credentials will be finalized as Phases 1–7 land.

### Backend & Tests
```powershell
cd backend
.\mvnw.cmd verify
```
```bash
cd backend
./mvnw verify
```

### Android Build & Unit Tests
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```
```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

---

## Implementation Status (§14 & §15)

| Area | Priority | Status | Notes |
|---|---|---|---|
| Repo scaffold, build pipeline & CI | `[MUST]` | Done (Phase 0) | Maven multi-module + Android Gradle + GH Actions |
| Core verification engine & `SimulationMain` | `[MUST]` | Done (Phase 1) | Pure Java 21, >=85% JaCoCo gate, 19/19 Appendix D PASS |
| Backend auth, RBAC, courses, rooms, sessions, audit chain | `[MUST]` | Done (Phase 2) | Flyway + Spring Security + Nimbus JWT + MockMvc tests |
| Attendance flow, Key Attestation (`STRICT`/`DEMO`), live monitor | `[MUST]` | Done (Phase 3) | Bouncy Castle OID `1.3.6.1.4.1.11129.2.1.17`, rate limit, startup guard |
| CSV export, scheduled retention/auto-close, seed data, Docker | `[MUST]` | Done (Phase 4) | Formula-injection safe CSV, Postgres 16 + Docker verified |
| Android auth & Keystore device binding (Phase 5) | `[MUST]` | Done (Phase 5) | Material 3 + Retrofit/OkHttp + Keystore EC P-256 + 10 JVM tests |
| Android Student flow (mark attendance, sensing, bunk math) | `[MUST]` | Done (Phase 6) | GPS/Wi-Fi/BLE sensing, FLAG_SECURE, BiometricPrompt, BunkMath |
| Android Teacher flow (start, security meter, present, monitor, review) | `[MUST]` | Done (Phase 7) | BLE advertiser + ETag 3s polling + CSV/XLSX/PDF FileProvider export |
| XLSX + PDF exports, timetable, room calibration | `[SHOULD]` | Done (Phase 7–8) | Apache POI 6.0.0 + OpenPDF 3.0.7 + Timetable & Room Calibration UI |
| Hindi (`values-hi`), dark mode, accessibility, full docs (`VIVA_QA`, etc.) | `[SHOULD]` | In progress (Phase 8) | Next: Hindi strings, accessibility, all 11 docs |
| Optional extras (TOTP 2FA, QR OTP, projector mode, notifications) | `[COULD]` | Planned (Phase 9) | Feature-flagged, off by default |
