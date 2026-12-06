# HAZRI System Architecture

## Overview

**Hazri (हाज़िरी)** separates client collection from authoritative server verification across three cleanly decoupled modules:

1. **`android/` (`com.xnacro.hazri`)**: Pure Java 17 single-activity Android application (`minSdk 26`, `targetSdk 36`) using Material 3, ViewBinding, Navigation Component, MVVM, and manual constructor DI (`AppContainer`). Collects foreground GPS, Wi-Fi BSSID scans, BLE room beacons, and signs exact payload bytes inside `AndroidKeyStore` via `BiometricPrompt.CryptoObject`.
2. **`backend/hazri-server` (`com.xnacro.hazri.server`)**: Spring Boot `4.2.0` REST backend (`/api/v1`), Flyway schema (`H2` dev/demo/test, `PostgreSQL 16` prod), Spring Security 7 + Nimbus HS256 JWT + opaque rotating refresh tokens, Bouncy Castle Android Key Attestation verifier (`STRICT` vs `DEMO`), Sliding Window rate limiter, CSV/XLSX/PDF streaming exporters, and `@Scheduled` retention/auto-close jobs.
3. **`backend/hazri-core` (`com.xnacro.hazri.core`)**: Pure Java 21 domain and verification engine with zero Spring, JPA, or Android dependencies. Implements the 10-layer `VerificationPipeline`, `OtpStrategy` family, `GeoMath`, `WifiSimilarity`, `SlidingWindowRateLimiter`, `BunkCalculator`, `CsvEscaper`, and adversarial simulator `SimulationMain`.

---

## Component Architecture

```mermaid
flowchart LR
    subgraph Android["Android Client (Java 17)"]
        UI["Student & Teacher UI + ViewModels"]
        Sens["LocationCollector, WifiScanner, BleScanner, BleAdvertiser"]
        Sec["KeystoreManager, BiometricSigner, TokenStore, IntegrityChecker"]
        Net["Retrofit + OkHttp + TokenAuthenticator"]
        UI --> Sens
        UI --> Sec
        UI --> Net
    end

    subgraph Server["hazri-server (Spring Boot 4.2.0)"]
        Filters["MaxRequestBodyFilter + JwtFilter + SlidingWindowRateLimiterFilter"]
        Ctrl["REST Controllers (/api/v1)"]
        Svc["AuditedAttendanceService -> StandardAttendanceService"]
        Attest["AndroidKeyAttestationVerifier (STRICT) / DevAttestationVerifier (DEMO)"]
        Repo["Spring Data JPA + Flyway (Postgres 16 / H2)"]
        Jobs["ScheduledMaintenanceJobs"]
        Net -->|"HTTPS JSON + Signed Envelope"| Filters --> Ctrl --> Svc
        Ctrl --> Attest
        Svc --> Repo
        Jobs --> Repo
    end

    subgraph Core["hazri-core (Pure Java 21)"]
        Pipe["VerificationPipeline (Rules 1..10)"]
        Otp["RotatingOtpStrategy / StaticOtpStrategy + BleTokenGenerator"]
        Math["GeoMath + WifiSimilarity + BunkCalculator"]
        Svc -->|"VerificationContext"| Pipe
        Pipe --> Otp
        Pipe --> Math
    end
```

---

## Key Flows

### 1. Student Activation & Hardware Key Binding

```mermaid
sequenceDiagram
    actor Teacher
    actor Student
    participant App as Android App
    participant API as Hazri Server
    participant KS as AndroidKeyStore

    Teacher->>API: POST /api/v1/courses/{id}/students
    API-->>Teacher: rollNo + one-time activationCode (8 chars)
    Student->>App: Enter rollNo + code + new password
    App->>API: POST /api/v1/auth/activate
    API-->>App: JWT + refreshToken (encrypted in TokenStore)
    App->>API: POST /api/v1/devices/challenge
    API-->>App: challengeId + nonce
    App->>KS: generateAttestedKey(secp256r1, nonce, biometricRequired)
    KS-->>App: publicKeyDer + attestationCertChain
    App->>API: POST /api/v1/devices/bind
    API->>API: Verify chain (STRICT Google roots or DEMO) & nonce
    API-->>App: ACTIVE (first device) or PENDING (device change) + refreshed JWT
```

### 2. Proxy-Proof Attendance Marking

```mermaid
sequenceDiagram
    actor Teacher
    actor Student
    participant App as Android App
    participant API as Hazri Server
    participant Core as VerificationPipeline

    Teacher->>API: POST /api/v1/sessions (room or ad-hoc GPS/Wi-Fi anchor)
    API-->>Teacher: Session OPEN (sessionId)
    Teacher->>API: GET /api/v1/sessions/{id}/live-secrets
    API-->>Teacher: Rotating 6-digit OTP + 8-byte BLE token
    Note over App: Student enters OTP -> foreground sensors start
    App->>API: POST /api/v1/sessions/{id}/attendance/challenge
    API-->>App: Single-use challengeId + nonce (60s TTL)
    Note over App: Collect 3-8 GPS fixes, Wi-Fi BSSIDs, BLE beacon hits
    App->>App: Serialize SignedAttendancePayload once to exact UTF-8 bytes
    App->>Student: BiometricPrompt (CryptoObject unlocking EC P-256 key)
    Student-->>App: Unlock & ECDSA SHA256 sign exact bytes
    App->>API: POST /api/v1/sessions/{id}/attendance (SignedEnvelope)
    API->>Core: Evaluate Layers 1..10
    Core-->>API: Decision (PRESENT / LATE / PENDING_REVIEW / REJECTED)
    API-->>App: Anti-oracle MarkAttendanceResponse (no scores or coords)
```

---

## Database Entity-Relationship Model

Flyway migrations [`V1__init.sql`](file:///backend/hazri-server/src/main/resources/db/migration/V1__init.sql) and [`V2__device_challenges.sql`](file:///backend/hazri-server/src/main/resources/db/migration/V2__device_challenges.sql) define 17 normalized tables:

```mermaid
erDiagram
    users ||--o{ courses : "owns (owner_teacher_id)"
    courses ||--o{ course_teachers : "co-teachers"
    courses ||--o{ roster_entries : "invitations"
    courses ||--o{ enrollments : "active students"
    courses ||--o{ timetable_slots : "weekly schedule"
    rooms ||--o{ timetable_slots : "scheduled room"
    courses ||--o{ class_sessions : "sessions"
    rooms ||--o{ class_sessions : "classroom anchor"
    class_sessions ||--o{ challenges : "single-use challenges"
    class_sessions ||--o{ attendance_records : "final status"
    class_sessions ||--o{ attendance_attempts : "immutable log"
    attendance_attempts ||--o{ attempt_location_samples : "purged after 30d"
    users ||--o{ device_challenges : "attestation nonce"
    users ||--o{ device_bindings : "attested keys"
    users ||--o{ refresh_tokens : "token family"
    users ||--o{ audit_log : "SHA-256 hash chain"
```

| Group | Tables | Notes |
|---|---|---|
| Identity & Access | `users`, `refresh_tokens`, `device_challenges`, `device_bindings` | `users` uses single-table inheritance (`STUDENT`, `TEACHER`, `ADMIN`) |
| Academics & Schedule | `courses`, `course_teachers`, `roster_entries`, `enrollments`, `rooms`, `timetable_slots` | `rooms` stores peppered SHA-256 Wi-Fi baseline fingerprints |
| Sessions & Attendance | `class_sessions`, `challenges`, `attendance_records`, `attendance_attempts`, `attempt_location_samples` | `attendance_attempts` captures raw telemetry; raw GPS rows purged at 30 days |
| Governance | `audit_log`, `system_settings` | `audit_log` forms a tamper-evident `prev_hash -> hash` SHA-256 chain |
