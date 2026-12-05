# HAZRI — Proxy-Proof Classroom Attendance System (Java)

**Master build brief for an autonomous coding agent (Google Antigravity)**

| | |
|---|---|
| Owner | Prince Kumar — B.Tech CSE (1st year), Government Engineering College, Jamui |
| Course | Object-Oriented Programming with Java (OOPS) — semester project |
| Product | **Hazri** (हाज़िरी = "attendance"). Rename if you find a better name, but keep it consistent everywhere |
| Base package / app id | `com.xnacro.hazri` |
| Mode | One-shot, end to end. Do not ask questions. Decide, document, build, test, verify. |

---

## 0. OPERATING RULES (read first, obey always)

1. **Read this whole file before writing any code.** Then create an *Implementation Plan* and a *Task List* (use your artifact system if available) that mirror §14, and keep the task list updated.
2. **Never stop to ask.** If something is ambiguous, pick the safest sensible option, implement it, and record it in `docs/DECISIONS.md` (decision · alternatives · reason).
3. **Priority tags:** `[MUST]`, `[SHOULD]`, `[COULD]`. Finish every MUST before any SHOULD, and every SHOULD before any COULD. If you run short of budget, cut from the bottom, never from the top, and list what was cut in the "Status" table of `README.md`. Correctness of the anti-proxy engine and a working end-to-end flow beat visual extras.
4. **Vertical slices, always green.** After each phase in §14: compile, run the tests, fix, then `git commit` (Conventional Commits). Never start a phase on a red build. Get a *walking skeleton* (teacher opens a session → student marks → teacher sees it) working early, then harden it.
5. **Verify, don't guess.** If you are not 100 % sure about an API (Android Keystore key attestation, BiometricPrompt with CryptoObject, Fused Location, BLE advertise/scan permissions, Spring Security, Flyway, springdoc), open the official documentation with the browser tool and check. Use the latest **stable** versions (no alpha/beta/RC/milestone) from official sources and pin exact versions. Avoid deprecated APIs when a stable replacement exists.
6. **No fake security.** Never write a check that always passes. If a check needs credentials or hardware you do not have (for example real device attestation on an emulator), implement the real logic behind an interface and add a clearly named `Dev*` implementation that cannot be enabled under the `prod` profile (application start-up must fail if it is).
7. **Readable by a first-year student.** Prince must explain every class in a viva. Small classes, intention-revealing names, Javadoc on every public type, comments that explain *why*. **No Lombok** (encapsulation must be visible in the source). No clever one-liners that hide logic.
8. **Secrets:** never commit real secrets. Ship `.env.example` and dev-only defaults that `prod` refuses.
9. **Missing tooling is not a reason to stall.** If the Android SDK/emulator is unavailable, still write the complete Android code, run everything else (backend build, tests, simulator) and document the exact steps to open and build it in Android Studio.
10. **Finish properly:** produce the Walkthrough artifact and the final report described in §15.

---

## 1. MISSION & SUCCESS CRITERIA

Build **Hazri**, a multi-class attendance platform for a whole college (not just the Java class), made of three deliverables:

- an **Android app (Java)** with two role-based experiences: **Student** and **Teacher**;
- a **Spring Boot (Java) backend** that is the *only source of truth*;
- a **pure-Java core engine** (zero framework dependencies) containing the verification logic, plus a **console simulator** that replays every cheating attempt and shows it being caught.

A teacher opens a class session. An enrolled student can be marked present **only if they are physically in that classroom, on their own registered phone, as themselves.**

### 1.1 Security stance (say this honestly in README.md and docs/THREAT_MODEL.md)

Nothing is "unhackable". The goal is **defense in depth**: make proxy attendance *hard, costly, detectable and auditable*.

- The client is never trusted. Every decision is made on the server.
- No single signal decides. An OTP alone can be forwarded on WhatsApp and GPS alone can be faked, so we combine independent proofs: **knowledge** (OTP) + **place** (GPS, Wi-Fi, Bluetooth) + **device** (hardware-attested key) + **person** (biometric) + **time** (single-use server challenge).
- A typed secret (the OTP) can be relayed by a friend. A value *sensed by the app from the environment* (GPS, Wi-Fi, BLE beacon) cannot be relayed by a human — it can only be forged by a **modified** app or special radio hardware, and the attestation layer exists to stop modified apps.
- Borderline cases go to the teacher as `PENDING_REVIEW` instead of silently passing or unfairly failing.
- Everything is written to a tamper-evident audit log.

### 1.2 Success criteria (the final demo must show all of these)

1. A teacher starts a session; students inside the class mark attendance in under 20 seconds.
2. A student at the hostel/home with the **correct OTP** is rejected.
3. A fake-GPS / mock-location app is detected (STRICT mode).
4. A second phone logged in with a friend's account cannot mark attendance.
5. A captured request cannot be replayed.
6. OTP brute force locks the attacker out.
7. The teacher sees a live roster, reviews flagged cases, overrides with a reason, and exports a report.
8. `mvn verify` is green and the console simulator prints every scenario in Appendix D with the expected verdict.

---

## 2. THREAT MODEL (summary — expand in docs/THREAT_MODEL.md)

| # | Attack | Stopped or detected by |
|---|---|---|
| T1 | A friend inside the class forwards the OTP to someone in the hostel | location + room-level proof sensed by the app; OTP rotates; single-use signed challenge |
| T2 | Fake-GPS / mock-location app | mock flag, attested genuine device + app signature, plausibility checks, room-level proof |
| T3 | Repackaged/patched APK, Frida/Xposed hooks, emulator farms | hardware key attestation (app signing digest, verified boot, locked device), rate limits |
| T4 | Using a friend's phone or sharing an account | one ACTIVE device key per student, per-use biometric, key invalidated on new biometric enrolment, teacher-approved device change |
| T5 | Replaying a captured request | single-use 60 s nonce inside the signed payload |
| T6 | OTP brute force | 5-attempt lockout, rate limits, constant-time compare |
| T7 | Screenshot or photo of the code | 30 s rotation, `FLAG_SECURE` on teacher screens, code is useless without the presence proofs |
| T8 | Teacher account compromise | lockout, short-lived JWT, audit trail, session start must be inside the room geofence, optional TOTP 2FA |
| T9 | IDOR / privilege escalation | ownership checks + authorization-matrix tests |
| T10 | Editing records or logs after the fact | reasoned overrides only, hash-chained audit log + verifier endpoint |
| T11 | Changing the phone's clock | server time is authoritative |
| T12 | Probing to learn the geofence by trial and error | anti-oracle responses, rate limits, rejection penalties |
| T13 | Student is in the building but not in the room | BLE / Wi-Fi room-level proof |

**Residual risks to document honestly (docs/SECURITY_LIMITS.md):** a teacher who ignores the flagged queue; a classmate who lends their unlocked phone *and* biometrics; GNSS radio spoofers against a GPS-only session (sessions with BLE/Wi-Fi proof catch this); a physically present proxy who sits in class for a friend.

---

## 3. TECH STACK (fixed — do not substitute)

**Backend** — Java 21 LTS (or a newer LTS if the toolchain and Spring Boot support it) · Maven multi-module · Spring Boot (latest stable; check start.spring.io) with Web, Validation, Security, Data JPA, Actuator and Flyway · JWT through Spring Security OAuth2 Resource Server (Nimbus) or jjwt · springdoc-openapi · H2 (dev/test) + PostgreSQL 16 (prod) · Bouncy Castle (attestation ASN.1 parsing only) · Apache POI (XLSX) · OpenPDF (PDF) · JUnit 5, AssertJ, Mockito, JaCoCo, Testcontainers (optional). **No Lombok, no MapStruct.**

**Android** — Java 17 language level (no Kotlin, no Compose) · minSdk 26 · compile/target = latest stable API level · latest stable Gradle + Android Gradle Plugin (check official docs) · Material 3 · ViewBinding · Navigation Component · Lifecycle ViewModel/LiveData · Retrofit + OkHttp + Gson · Google Play Services Location · AndroidX Biometric · Android Keystore (EC P-256) · MPAndroidChart (optional).

**Tooling** — Git, Docker + Compose, GitHub Actions.

---

## 4. FEATURES BY ROLE

### Student
- `[MUST]` Activate account (roll number + one-time activation code → choose password) · login / logout · token refresh.
- `[MUST]` Device-binding wizard (one active device per student) with a clear status: Active / Pending approval / Demo.
- `[MUST]` "Live now" sessions for my courses; **Mark attendance** (the full pipeline of §5) with step-by-step feedback and friendly outcomes.
- `[MUST]` My attendance: per-course percentage, history with status chips, below-75 % warning, **bunk / catch-up calculator** (Appendix C).
- `[SHOULD]` Today's timetable · Hindi + English · dark mode · privacy and consent screen · calendar heat-map.
- `[COULD]` Push notification when a session opens (behind a `NotificationGateway` interface; FCM implementation optional).

### Teacher (the extra powers)
- `[MUST]` Login · my courses · create course · add students / import roster CSV · generate and share activation codes.
- `[MUST]` Start a session (room or current location; OTP mode, step, marking window, late-after, radius) with the **Session Security Meter**.
- `[MUST]` **Present mode** — huge rotating code, countdown ring, screen kept on, `FLAG_SECURE`; also runs the BLE beacon.
- `[MUST]` Live monitor — counters, searchable roster, status chips; review `PENDING_REVIEW` cases with an evidence summary → approve/reject with a note; manual override (Present / Late / Absent / Excused) **with a mandatory reason**; close / extend / cancel; auto-close.
- `[MUST]` Analytics — per-student %, defaulters (below a configurable threshold, default 75 %), per-session trend; CSV export + Android share sheet.
- `[MUST]` Approve / reject device-change requests for own students.
- `[SHOULD]` XLSX + PDF export · room calibration · weekly timetable with "Start now" · bulk actions.
- `[COULD]` Co-teacher UI · announcements · teacher TOTP 2FA · session notes · excuse/leave workflow.

### Admin (API + Swagger + seed data is enough)
- `[MUST]` Create teachers (single/CSV), rooms, system security settings (mode + thresholds), audit viewer + chain verification.
- `[COULD]` Android admin screens.

---

## 5. THE ANTI-PROXY ENGINE (the heart of the project)

### 5.1 Layers

| # | Layer | Proves | Verified how (always on the server) | Failure class |
|---|---|---|---|---|
| 1 | Session, enrollment, time window | right class, right time | session is `OPEN`, student enrolled, inside the marking window | HARD |
| 2 | Teacher's OTP | knowledge | rotating HMAC code (§5.2) | HARD |
| 3 | Server challenge (nonce) | freshness, anti-replay | single-use, 60 s TTL, bound to this student + session | HARD |
| 4 | Device-bound signature | right phone | ECDSA signature checked with the student's bound public key | HARD |
| 5 | Hardware key attestation | genuine, unmodified app on a genuine, locked device | verified at binding time (§5.5) | HARD at binding (STRICT) |
| 6 | Biometric-gated key | right person | the key can only sign after a fresh fingerprint/face check; attestation proves user-auth is required | HARD (STRICT) |
| 7 | GPS geofence | right place (coarse) | §5.3 | HARD far away, SOFT near the edge |
| 8 | Spoof and plausibility checks | the GPS is real | mock flag, impossible jumps, too-perfect coordinates | HARD for mock flag in STRICT, otherwise SOFT |
| 9 | Room-level proof: BLE beacon and/or Wi-Fi fingerprint | right *room* | §5.4 | SOFT (large risk) |
| 10 | Behavioural and network anomalies | collusion patterns | timing, shared-IP clusters, repeated rejections | SOFT |
| 11 | Teacher review and audit trail | a human in the loop | flagged queue, reasoned overrides, hash-chained log | — |

**Session security level** (shown to the teacher before opening): `HIGH` = room-level proof enabled (BLE and/or Wi-Fi) · `MEDIUM` = GPS only, with a strong anchor (accuracy ≤ 30 m, or a calibrated room) · `LOW` = GPS only with a weaker anchor, or GPS only with a STATIC OTP. Warn clearly on LOW.

### 5.2 Rotating OTP

- Strategy interface `OtpStrategy` with two implementations chosen per session: `RotatingOtpStrategy` (default) and `StaticOtpStrategy`.
- **Rotating:** per-session secret of 32 random bytes (`SecureRandom`). `code = truncate(HMAC-SHA256(secret, bigEndian(floor(epochSeconds / step))))` using RFC 4226/6238-style dynamic truncation, 6 digits. `step` ∈ {15, 30, 60} seconds, default 30. Accept the current and the previous step only.
- **Static:** one random 6-digit code per session, valid while the session is open; the teacher can regenerate it (the old code dies immediately). Useful for classrooms without a projector; the Security Meter reflects the weaker choice.
- Server time only. The student's phone clock is irrelevant. The teacher's app shows the code and a countdown computed from the server-provided `serverTime` and `validUntil`.
- The secret is stored encrypted at rest (AES-GCM, key from environment) and never appears in any DTO, log line or exception message.
- Attempt control: max **5** wrong OTPs per student per session, then `OTP_LOCKED` for that session (the teacher sees it as an event); per-IP and per-user sliding-window rate limits; compare in constant time (`MessageDigest.isEqual`).
- `GET /sessions/{id}/live-secrets` (OTP + beacon tokens) is callable only by the session's teacher(s), rate-limited, never cached.

### 5.3 GPS geofence

- **Anchor** = the point students are measured against. Source: the `Room` if the session has one (calibrated centre + radius), otherwise the teacher's own position captured at session start (average of ≥ 5 fixes; refuse if the best accuracy is worse than `anchor-max-accuracy-m` and tell the teacher to step near a window). If a Room is set, the teacher's anchor must itself fall inside the Room's geofence, else refuse with `TEACHER_NOT_AT_ROOM`.
- The student app sends **3–8 location samples** gathered over ≥ 3 seconds: `lat, lng, accuracyM, ageMs, isMock, provider, elapsedRealtimeNanos`.
- Server algorithm: discard samples older than `max-sample-age-ms` or with accuracy worse than `max-acceptable-accuracy-m`; if fewer than `min-samples` remain → retryable rejection `LOCATION_INSUFFICIENT`. Estimated position = per-axis median; `distance = haversine(estimate, anchor)`; `adjusted = max(0, distance − min(medianAccuracy, accuracy-cap-m))`.
- Bands: `adjusted ≤ radius` → PASS · `≤ hard-reject-radius` → SOFT_FAIL (edge band) · `> hard-reject-radius` → HARD_FAIL `LOCATION_OUTSIDE`.
- Spoof/plausibility: any sample with `isMock == true` → HARD_FAIL `MOCK_LOCATION` in STRICT (SOFT in DEMO). All samples identical to ≥ 7 decimals, accuracy exactly 0, or implied speed between samples above `max-speed-mps` → SOFT `LOCATION_IMPLAUSIBLE`.
- The server never sends the anchor, the radius or any distance to students.

### 5.4 Room-level proof (BLE beacon and Wi-Fi fingerprint)

GPS cannot tell one classroom from the corridor, and many college classrooms have no Wi-Fi, so room-level proof has two independent providers behind a `RoomProofProvider` interface. A session enables each provider only if it can work (BLE: teacher's phone can advertise; Wi-Fi: baseline has ≥ `min-baseline-aps` access points).

**BLE beacon token (preferred; needs no infrastructure)**
- While a session is open, the **teacher's phone advertises** a Bluetooth LE beacon carrying an 8-byte token: `token = first8(HMAC-SHA256(secret, "BLE|" + floor(epochSeconds / 30)))`. Use low TX power so only phones in roughly the same room hear it. (Respect the 31-byte legacy advertising limit: short service UUID for filtering, token in service data or manufacturer data, scan response if needed.)
- The teacher's app fetches the tokens for the current and next step from the server and rotates the advertised payload on schedule.
- During marking the student app scans for ≤ 6 s and submits the strongest `{token, rssi, ageMs}` hits plus a `scanStatus` (`COMPLETED` or `UNAVAILABLE`). The server accepts the current and the previous step. The token is never displayed anywhere, so no human can type or forward it — only a **modified** app could forge it.
- Provider results: `PASS` (a valid token heard, RSSI ≥ `min-rssi`) · `FAIL` (scan completed, no valid token) · `UNAVAILABLE` (could not scan: Bluetooth off, permission denied, unsupported).

**Wi-Fi fingerprint (when the room has ≥ 3 access points)**
- At session start the teacher's phone submits a scan `{bssid, rssi}[]`; the server builds the session baseline (merged with the Room's calibrated baseline if present). Only `HMAC-SHA256(pepper, bssid)` is stored — never raw BSSIDs.
- The student submits a scan taken ≤ `max-scan-age-ms` earlier. `similarity` = weighted Jaccard over the union of access points with weight `max(0, rssi + 95)`. `≥ pass-similarity` → `PASS` · `< fail-similarity` → `FAIL` · in between → `WEAK` · no scan → `UNAVAILABLE`.

**Combining:** if any enabled provider returns `PASS`, the room-level result is PASS (0 points). Otherwise the room-level points are the **highest** points among the enabled providers' results (Appendix B). If no provider is enabled the layer is skipped and the security level is at most MEDIUM.

### 5.5 Device binding and hardware attestation

- **One student = one active device.** At first login the app runs the binding wizard:
  1. `POST /devices/challenge` → server nonce (single-use, 5 min TTL).
  2. The app generates an **EC P-256 key pair in the Android Keystore** (alias `hazri_device_key`) with: purpose SIGN, digest SHA-256, **attestation challenge = the nonce**, **user authentication required for every use** (strong biometric; key invalidated when new biometrics are enrolled), StrongBox when available (fall back to TEE).
  3. `POST /devices/bind` with the public key, the attestation certificate chain and basic device info.
  4. The server verifies and stores the **public key**. First binding → `ACTIVE`. A later binding for a student who already has an ACTIVE device → `PENDING` until their teacher or an admin approves (the old binding then becomes `REVOKED`).
- Access and refresh tokens carry the `deviceKeyId`. A login from another phone yields a session that cannot sign attendance — this kills account sharing.
- If the phone has no strong biometric but has a screen lock, and `allow-credential-fallback` is true, bind a key that accepts the device credential and add the risk points from Appendix B. Otherwise show a fix-it screen.
- `AndroidKeyAttestationVerifier` (STRICT) checks: the chain validates up to a configured Google attestation root (trust anchors loaded from config/resources; document how to refresh them); the leaf's attestation extension (OID `1.3.6.1.4.1.11129.2.1.17`) is parsed with Bouncy Castle; **challenge equals the issued nonce**; attestation security level is TEE or StrongBox; **verified boot state = Verified and device locked = true**; key purpose = SIGN, algorithm = EC, origin = GENERATED; user authentication is required; **attestation application id matches the allowed package name and an allowed signing-certificate SHA-256 digest** (config list); OS patch level not older than `max-os-patch-age-months` (soft). Optionally consult Google's attestation revocation list (soft failure if unreachable).
- `DevAttestationVerifier` (DEMO only): accepts software-backed/emulator chains, stores `trustLevel = DEMO`, logs a loud warning, and the app shows a visible "DEMO security" chip. **Startup guard:** `prod` profile + DEMO verifier ⇒ the application refuses to start.

### 5.6 Attendance flow

1. Teacher `POST /sessions` → the server creates the session (secret, anchor, baselines, security level) in state `OPEN`. The teacher app shows the code (Present mode) and advertises the BLE token.
2. The student app lists active sessions for the student's courses (`GET /sessions/active`) — no secrets, no coordinates.
3. Student taps **Mark attendance** → `POST /sessions/{id}/attendance/challenge` → `{challengeId, nonce, expiresAt, requires{ble, wifi, biometric}}`.
4. Student types the OTP. The app gathers location samples, a Wi-Fi scan and a BLE scan (in parallel, ≤ 6 s) plus local integrity flags, and builds the **signed payload** (§5.8).
5. A biometric prompt unlocks the Keystore key; the app signs the payload and sends `POST /sessions/{id}/attendance`.
6. The server loads the context, runs the core `VerificationPipeline`, stores an `AttendanceRecord` or an `AttendanceAttempt`, writes the audit log and replies `{outcome, reasonCodes[], hint}`.
7. The teacher's live view reflects the change within about 3 seconds.

### 5.7 Decision logic

```
any HARD_FAIL                      -> REJECTED  (attempt logged)
else riskScore >= rejectThreshold  -> REJECTED  (RISK_TOO_HIGH)
else riskScore >= flagThreshold    -> PENDING_REVIEW  (teacher approves or rejects)
else                               -> PRESENT, or LATE if after lateAfter
```

- Every retry needs a **fresh challenge**. Retryable rejections: `OTP_INVALID` (until lockout), `LOCATION_INSUFFICIENT`, `CHALLENGE_EXPIRED`, `BIOMETRIC_REQUIRED` — only while the marking window is open.
- Idempotency: a second submission by a student who already has a record returns that record's outcome plus `ALREADY_MARKED` — never an error, never a duplicate row.
- `PENDING_REVIEW` is not counted as attended until the teacher approves it.

### 5.8 Signed envelope (no canonicalisation pitfalls)

The attendance request body is `{ "payload": "<base64url(UTF-8 JSON)>", "signature": "<base64 DER ECDSA-SHA256>" }`.

- The client signs the **exact payload bytes** with the biometric-gated Keystore key.
- The server verifies the signature over those exact bytes with the student's ACTIVE public key, **then** parses the JSON and treats *only* the parsed, signed fields as input.
- Payload fields: `v, sessionId, studentId, challengeId, nonce, otp, location{samples[]}, wifi{scans[]}, ble{scanStatus, hits[]}, device{appVersion, sdkInt, flags{debuggable, emulator, rootSuspected, developerOptions, usbDebugging, mockProviderApps}}`.
- The server checks that `sessionId` equals the URL, `studentId` equals the authenticated principal, and that `challengeId`/`nonce` match an unused, unexpired challenge issued to exactly this student and session.
- Create `docs/test-vectors/signed-envelope.json` (fixed test key, payload, signature). The backend test **and** an Android JVM unit test must both verify against it.

### 5.9 Anti-oracle rules

An attacker must not be able to learn the geofence or the thresholds by trial and error.

- Students receive only a coarse `outcome`, coarse `reasonCodes` and a friendly generic `hint` ("Move closer to the classroom and try again", "Turn on Bluetooth and Wi-Fi"). **Never** distances, coordinates, radii, similarity scores, BSSIDs or thresholds.
- Teachers see an **evidence summary** per flagged record (for example `GPS: edge band · BLE: not heard · Wi-Fi: n/a · Attestation: OK · Biometric: strong`), still without raw coordinates.
- Rejections are rate-limited per user and per IP; recent rejections add risk points to later attempts.

---

## 6. DATA MODEL (Flyway migrations `V1__…`; UUID primary keys; all timestamps UTC `Instant`)

| Table / entity | Key fields |
|---|---|
| `users` — abstract `User` → `Student`, `Teacher`, `Admin` (single-table inheritance, role discriminator) | id, role, fullName, email (unique), rollNo (students, unique), employeeId (teachers), passwordHash (Argon2id, or BCrypt cost ≥ 12), status (`INVITED, ACTIVE, DISABLED`), failedLogins, lockedUntil, createdAt |
| `roster_entries` | id, courseId, rollNo, fullName, email, activationCodeHash, activationExpiresAt, activatedAt |
| `courses` | id, code, name, term, batchLabel, ownerTeacherId, createdAt |
| `course_teachers` | courseId, teacherId (co-teachers) |
| `enrollments` | courseId, studentId, enrolledAt — unique(courseId, studentId) |
| `timetable_slots` `[SHOULD]` | courseId, dayOfWeek, startTime, endTime, roomId |
| `rooms` | id, name, building, centerLat, centerLng, radiusM, calibratedAt, wifiBaseline (JSON: hashed BSSID → average RSSI) |
| `class_sessions` | id, courseId, teacherId, roomId?, adHoc, status (`SCHEDULED, OPEN, CLOSED, CANCELLED`), otpMode, otpStepSeconds, secretEnc, staticCodeHash?, anchorLat, anchorLng, anchorAccuracyM, wifiBaseline (JSON), bleEnabled, securityLevel, securityMode (mode at open time), radiusM, openedAt, closesAt, lateAfter, closedAt |
| `attendance_records` | id, sessionId, studentId, status (`PRESENT, LATE, ABSENT, EXCUSED, PENDING_REVIEW`), source (`SELF, TEACHER_OVERRIDE, REVIEW_APPROVED`), riskScore, evidenceSummary (JSON, no raw coordinates), reasonCodes, markedAt, decidedBy?, decisionNote? — unique(sessionId, studentId) |
| `attendance_attempts` | id, sessionId, studentId, outcome, reasonCodes, riskScore, ipHash, createdAt (every attempt, including rejected ones) |
| `attempt_location_samples` | attemptId, raw samples JSON — deleted by the retention job after `raw-location-retention-days` |
| `challenges` | id, sessionId, studentId, nonce, issuedAt, expiresAt, consumedAt |
| `device_bindings` | id, studentId, publicKeyDer, keyId, trustLevel (`HARDWARE, DEMO`), attestationSummary (JSON), deviceModel, osVersion, status (`ACTIVE, PENDING, REVOKED, REJECTED`), boundAt, decidedBy? |
| `refresh_tokens` | id, userId, tokenHash, deviceKeyId?, expiresAt, revokedAt, replacedById (rotation + reuse detection) |
| `audit_log` | id (sequence), actorId?, action, entityType, entityId, metadata JSON, ipHash, createdAt, prevHash, hash = SHA-256(prevHash ‖ canonical row) — append-only |
| `system_settings` | key, value (security mode and thresholds overridable by an admin) |

Rules: database constraints back every uniqueness/ownership rule (do not rely on service code alone); indexes on `(sessionId)`, `(studentId, sessionId)`, `(courseId)`; no cascading deletes on attendance data (disable users instead).

---

## 7. REST API (prefix `/api/v1`, JSON, RFC 7807 `application/problem+json` errors with a stable `code`)

| Area | Endpoints | Who |
|---|---|---|
| Auth | `POST /auth/activate` (rollNo + activation code + new password) · `POST /auth/login` · `POST /auth/refresh` · `POST /auth/logout` · `GET /me` | public / any |
| Devices | `POST /devices/challenge` · `POST /devices/bind` · `GET /devices/me` · `GET /devices/pending` · `POST /devices/{id}/approve` · `POST /devices/{id}/reject` | student; teacher/admin |
| Courses | `GET /courses` · `POST /courses` · `GET /courses/{id}` · `POST /courses/{id}/students` · `POST /courses/{id}/roster/import` (CSV) · `GET /courses/{id}/roster` (with activation status) | teacher |
| Rooms | `GET /rooms` · `POST /rooms` · `POST /rooms/{id}/calibrate` | teacher/admin |
| Sessions (teacher) | `POST /sessions` · `GET /sessions/{id}` · `GET /sessions/{id}/live-secrets` · `GET /sessions/{id}/live` (ETag / If-None-Match) · `POST /sessions/{id}/close` · `/extend` · `/cancel` · `POST /sessions/{id}/records/{studentId}/override` · `POST /sessions/{id}/records/{studentId}/review` | teacher (owner or co-teacher) |
| Sessions (student) | `GET /sessions/active` · `POST /sessions/{id}/attendance/challenge` · `POST /sessions/{id}/attendance` | student |
| Reports | `GET /reports/students/me` · `GET /reports/students/me/bunk-calculator?courseId=` · `GET /reports/courses/{id}/summary?from=&to=` · `GET /reports/courses/{id}/defaulters?threshold=` · `GET /reports/courses/{id}/export?format=csv` (also `xlsx`, `pdf`) | student; teacher |
| Admin | `POST /admin/users/import` (CSV) · `GET /admin/settings` · `PUT /admin/settings` · `GET /admin/audit` · `GET /admin/audit/verify` (recomputes the hash chain) | admin |
| Ops | `GET /actuator/health` only; Swagger UI only in the `dev` and `demo` profiles | — |

---

## 8. OOP & DESIGN REQUIREMENTS (this is a Java OOPS project — make the concepts visible)

Use each of the following **deliberately and visibly**, and map them in `docs/OOP_CONCEPTS.md` (concept → class/file → one-line plain-English explanation → real-life analogy for the viva):

- **Abstraction:** abstract `User`; interfaces `OtpStrategy`, `VerificationRule`, `RoomProofProvider`, `DeviceAttestationVerifier`, `ReportExporter`, and a time source (`java.time.Clock`).
- **Encapsulation:** private state + validated constructors; immutable value objects (`GeoPoint`, `LocationSample`, `WifiScan`, `RiskScore`, `SessionWindow`); `ClassSession` guards its own lifecycle (no public setter for `status`).
- **Inheritance:** `User → Student | Teacher | Admin`; exception hierarchy `HazriException → ValidationException | AuthorizationException | VerificationException | ConflictException`; `AbstractVerificationRule` (template method).
- **Polymorphism:** the pipeline runs a `List<VerificationRule>` polymorphically; OTP strategies, room-proof providers and report exporters are swapped at run time.
- **Composition over inheritance:** `VerificationPipeline` is composed of rules; services receive collaborators through constructors.
- **Design patterns (name them in code comments):** Strategy (OTP, location policy), Chain of Responsibility / Pipeline (verification), Template Method (`AbstractVerificationRule`), State (`SessionState`: Scheduled → Open → Closed/Cancelled), Factory (`OtpStrategyFactory`, `ReportExporterFactory`), Builder (`SessionConfig`, `VerificationContext`), Observer (domain events → audit log + live view), Decorator (`AuditedAttendanceService` wrapping `AttendanceService`), Adapter (attestation library → `AttestationResult`), Repository, DTO.
- **Java language features (use them naturally, not as decoration):** generics (`Result<T>`), collections (`Map`, `Set`, `Deque` inside the sliding-window rate limiter), streams + lambdas, `Optional`, records for value objects/DTOs, enums with behaviour (`AttendanceStatus`, `ReasonCode` carrying its student-safe hint), a **sealed interface** `RuleOutcome = Pass | SoftFail(points, code) | HardFail(code)`, switch expressions, text blocks, `java.time`, `Comparable`/`Comparator`, `equals`/`hashCode`, default methods, nested/inner/anonymous classes, varargs, try-with-resources, custom checked and unchecked exceptions, `ScheduledExecutorService` / `@Scheduled` for auto-close, `ConcurrentHashMap`, file I/O (CSV import/export). (The Android module avoids records and sealed types.)
- **SOLID:** one-line justification of each letter with an example from this codebase in `OOP_CONCEPTS.md`.

---

## 9. BACKEND IMPLEMENTATION RULES

- **Module split:** `hazri-core` has *zero* dependencies on Spring, JPA or Android. It contains value objects, `VerificationPipeline` + rules, OTP strategies, geo/Wi-Fi maths, risk scoring, the rate limiter, the bunk calculator, CSV utilities and the `SimulationMain` console simulator. `hazri-server` depends on core and contains controllers, services, JPA entities, security, persistence and reports. The server builds a `VerificationContext` from the database and calls the pipeline; the pipeline never touches I/O.
- Package by feature in the server: `auth, user, course, room, session, attendance, device, report, admin, audit, config, common`. Layers: controller → service → repository. Entities never leave the service layer; controllers speak DTO records; mappers are hand-written.
- **Time:** inject a `java.time.Clock` everywhere; no `Instant.now()` in business code. Store UTC; default display zone `Asia/Kolkata`.
- **AuthN/Z:** stateless JWT access token (15 min) + opaque rotating refresh token (hash stored; reuse of an old refresh token revokes the whole family). Method-level security (`@PreAuthorize`) **plus** explicit ownership checks in services (a teacher touches only their own courses/sessions; a student reads only their own data). Password policy ≥ 10 characters; account lockout after 5 failures with exponential back-off.
- **Rate limiting:** implement `SlidingWindowRateLimiter` yourself in core (uses `Deque` / `ConcurrentHashMap`) and wire it as a servlet filter for login, challenge and attendance endpoints. Return `429` with `Retry-After`.
- **Validation:** Bean Validation on every request DTO; reject unknown fields; array caps (≤ 10 location samples, ≤ 60 Wi-Fi entries, ≤ 20 BLE hits); max request body 256 KB.
- **Persistence:** H2 (file) for `dev`, H2 (memory) for tests, PostgreSQL for `prod`; Flyway owns the schema (`ddl-auto=validate`).
- **Jobs (`@Scheduled`, using the injected Clock):** auto-close sessions at `closesAt`; purge expired challenges; purge raw location samples after the retention window; clean expired refresh tokens.
- **Audit:** every security-relevant action (login, activation, binding, session open/close, override, review, export, admin change, lockout) goes through one `AuditService` that maintains the hash chain. `GET /admin/audit/verify` must detect any edited or deleted row.
- **Exports:** CSV `[MUST]` (hand-written, correctly escaped, **formula-injection safe**: prefix cells starting with `=`, `+`, `-` or `@` with `'`); XLSX (Apache POI) and PDF (OpenPDF) `[SHOULD]` behind `ReportExporter`.
- **Errors:** one `@RestControllerAdvice`; never leak stack traces, SQL or which hidden check failed; include a `traceId`.
- **Config:** everything in Appendix A is a typed `@ConfigurationProperties` record with validation and a documented default in `application.yml`. Profiles: `dev` (DEMO mode, Swagger on), `demo` (seeded data), `prod` (STRICT, no Swagger, secrets mandatory — the app **fails to start** if any are missing or still default).
- **Seed (`demo` profile):** 1 admin, 2 teachers, 1 course "OOPS with Java", 29 students (one-time activation codes printed to the console), 1 uncalibrated room. Credentials documented in the README and flagged demo-only.

---

## 10. ANDROID APP SPECIFICATION (Java)

### 10.1 Architecture
Single activity + Navigation Component; MVVM (`ViewModel` + `LiveData` + `Repository`); manual DI through an `AppContainer` (no Hilt/Dagger). Packages: `ui.auth`, `ui.student.*`, `ui.teacher.*`, `data.remote` (Retrofit services + DTOs), `data.repo`, `domain`, `security` (`KeystoreManager`, `AttestationHelper`, `BiometricSigner`, `IntegrityChecker`, `TokenStore`), `sensing` (`LocationCollector`, `WifiScanner`, `BleScanner`, `BleAdvertiser`), `util`. A launcher gate routes by role: student → `nav_student`, teacher → `nav_teacher`. API base URL comes from `BuildConfig` (debug: `http://10.0.2.2:8080/api/v1/` for the emulator, overridable with the laptop's LAN IP; release: HTTPS value from `gradle.properties`).

### 10.2 Student screens
1. **Welcome / Login / Activate** — roll number + activation code → choose password.
2. **Device setup wizard** — explains why, checks screen lock + enrolled biometric, generates the key, binds, shows status (ACTIVE / PENDING approval / DEMO).
3. **Home** — greeting, a "Live now" card for any open session of my courses (big *Mark attendance* button), today's timetable, attendance rings per course with a warning chip under 75 %.
4. **Mark attendance** — state machine `MarkState`: IDLE → CHECKING_PERMISSIONS → READY → COLLECTING → AWAITING_BIOMETRIC → SUBMITTING → DONE/ERROR. Large 6-digit OTP entry; an animated checklist that ticks each proof as it completes (Location · Room signal · Device · Fingerprint); a result screen with a friendly outcome and hint; haptic feedback. Request only **precise, foreground** location; guide the user to enable Location, Bluetooth and Wi-Fi *before* the OTP step. `FLAG_SECURE` on this screen.
5. **My attendance** — per-course %, session history with status chips, a plain explanation of `PENDING_REVIEW`, the **bunk / catch-up calculator** (Appendix C).
6. **Profile & device** — device status, request device change, language (English/Hindi), privacy & consent text (location is read only while marking; nothing in the background).

### 10.3 Teacher screens
1. **Home** — today's classes (from the timetable), *Start now*, courses, badges for pending reviews and pending device approvals.
2. **Course detail** — roster with activation status, per-student %, defaulters, add student, import CSV (system file picker), share activation codes.
3. **Start session** — course, room or "use my current location", OTP mode, step, marking window, late-after, radius; a live **Session Security Meter** (HIGH / MEDIUM / LOW with reasons: anchor accuracy, BLE ready, Wi-Fi baseline size, OTP mode); warns on LOW.
4. **Live session** — big countdown ring, current code, counters (Present · Late · Pending review · Not yet), searchable list with status chips, flagged-case cards (evidence summary → Approve / Reject with note), manual override with mandatory reason, Close / Extend / Cancel. **Present mode:** full-screen huge code, keep-screen-on, `FLAG_SECURE`, runs the BLE advertiser. Live data by polling every ~3 s with ETag.
5. **History & analytics** — per-session trend, per-student drill-down, defaulters, export CSV/XLSX/PDF → Android share sheet via `FileProvider`.
6. **Device approvals**, **Room calibration** (stand in the room; averages GPS + Wi-Fi over 30 s), **Settings**.

### 10.4 Sensing and anti-tamper (client side is advisory only — the server decides)
- `LocationCollector`: Fused Location, high accuracy, 3–8 fresh samples over 3–6 s; record `isMock` (`Location.isMock()` on API 31+, `isFromMockProvider()` below).
- `WifiScanner`: use the latest scan results (they need location permission and Location services ON on modern Android); never require a Wi-Fi *connection*.
- `BleScanner` / `BleAdvertiser`: handle the Android 12+ Bluetooth permissions and the legacy ones below; low TX power; degrade gracefully (report `UNAVAILABLE`, never crash).
- `IntegrityChecker`: debugger attached, emulator heuristics, common root indicators, developer options, USB debugging, installed mock-location apps. It only *reports* flags — a local "block" is trivially skipped by an attacker, so the server uses them as signals.
- STRICT needs a screen lock and an enrolled strong biometric; show a friendly fix-it screen otherwise.

### 10.5 Networking and storage
Retrofit + OkHttp interceptors (auth header, `X-Request-Id`), an `Authenticator` for refresh-token rotation, sane timeouts, certificate pinning configurable per build type. Tokens are encrypted with an Android Keystore AES-GCM key. `android:allowBackup="false"` + data-extraction rules; `network_security_config` forbids cleartext in release and allows it only for dev hosts in debug; R8 minification on for release; never log tokens, OTPs or coordinates.

### 10.6 UX quality bar
Material 3 (dynamic colour with a calm indigo/teal fallback palette), light + dark, 8 dp grid, edge-to-edge, big readable numerals for codes, skeleton / empty / error states on every list, pull-to-refresh, haptics on success and failure, accessibility (content descriptions, ≥ 48 dp targets, font scaling), reduce-motion respected, English + Hindi (`values-hi`) for every user-visible string, human-readable messages mapped from `ReasonCode` (never raw codes).

---

## 11. CROSS-CUTTING SECURITY & PRIVACY CHECKLIST

- OWASP ASVS-lite pass over injection, authentication, session management, access control, cryptography, error handling and logging. Record it in `docs/SECURITY_CHECKLIST.md`.
- **Crypto:** platform/JDK crypto only (AES-GCM with a fresh random 96-bit nonce, HMAC-SHA256, ECDSA P-256, `SecureRandom`). No home-made crypto, no MD5/SHA-1, constant-time comparison for secrets.
- **Transport:** HTTPS only in `prod` (HSTS, secure headers, CORS closed, no wildcard origins). Document the HTTPS-tunnel approach for demos.
- **Logging:** no tokens, OTPs, passwords, raw coordinates or BSSIDs in logs; include request/trace ids; IPs stored only hashed with a pepper.
- **Dependencies:** pinned versions; add a dependency-vulnerability scan task (OWASP Dependency-Check or equivalent) `[SHOULD]`.
- **Privacy** (aligned with the spirit of India's DPDP Act 2023 — informational, not legal advice): explicit consent screen, purpose limitation (location read only while marking, never in the background), data minimisation (hashed BSSIDs, evidence summaries instead of raw coordinates for teachers), raw samples deleted after the retention window, students can see their own attendance data. Write `docs/PRIVACY.md`.
- **Abuse limits:** exports only for the teacher's own courses and audited; bulk endpoints rate-limited.
- **Fail closed:** if a security dependency is unavailable in `prod` (attestation roots missing, secret missing), refuse to start or refuse the operation — never "skip the check".

---

## 12. TESTING & QUALITY GATES

**Core (`hazri-core`)** — JUnit 5 + AssertJ, ≥ 85 % line coverage on rules and strategies (JaCoCo gate):
- Haversine against known city-pair distances; geofence bands including edge cases (accuracy cap).
- `RotatingOtpStrategy` with a fixed Clock: step boundaries, previous-step grace, replay after expiry, different secrets → different codes, an RFC-style test vector.
- Wi-Fi weighted Jaccard (identical, disjoint, partial, tiny baseline → layer skipped).
- Every rule and the whole `VerificationPipeline` against **all scenarios in Appendix D** (table-driven; the simulator uses the same fixtures).
- `SlidingWindowRateLimiter` (include a concurrency test), bunk-calculator formulas, CSV escaping + formula-injection guard.

**Server (`hazri-server`)** — Spring Boot Test + MockMvc on H2:
- Full happy path: activate → login → bind (Dev verifier) → teacher starts session → student marks → teacher sees it → close → report/export.
- **Attack tests:** six wrong OTPs ⇒ locked; reused nonce; expired nonce; tampered payload; signature by a different key; student A's token with student B's payload; unbound / pending / revoked device; closed session; not enrolled; mock flag in STRICT; far location; rate limit 429.
- **Authorization matrix test:** every endpoint × every role × owner/non-owner ⇒ expected 200/403/404 (guards against IDOR).
- Attestation verifier: unit tests with synthetic certificate chains built inside the test (valid, wrong challenge, software-only level, unlocked bootloader, wrong package, wrong signer digest, expired certificate).
- Audit-chain verification detects a tampered row. Startup-guard test: `prod` + Dev verifier ⇒ context fails to start.
- Flyway migrations apply cleanly on H2 **and** PostgreSQL (Testcontainers if Docker is present, otherwise skip with a clear message).

**Android** — JVM unit tests for pure logic (signed-envelope test vector, reason-code → string mapping, bunk calculator, validators). If an emulator exists, add one Espresso smoke test for login.

**Gates before "done":** `mvn -f backend/pom.xml verify` green · `./gradlew testDebugUnitTest assembleDebug` green (when the SDK is present) · simulator output matches Appendix D · no TODO/FIXME left in MUST code · no secrets in git history.

---

## 13. REPOSITORY LAYOUT & DOCUMENTATION

```
hazri/
├── README.md                  5-minute quick start, architecture at a glance, demo credentials, Status table (MUST/SHOULD/COULD)
├── HAZRI_PROMPT.md            this brief (keep it)
├── docker-compose.yml         backend + PostgreSQL
├── .env.example  .gitignore  .editorconfig
├── .github/workflows/ci.yml   backend verify + Android unit tests / assembleDebug
├── backend/
│   ├── pom.xml                parent (dependency management, Java toolchain)
│   ├── hazri-core/            pure-Java engine + SimulationMain
│   └── hazri-server/          Spring Boot app (+ multi-stage, non-root Dockerfile)
├── android/                   Android Studio project (Java), applicationId com.xnacro.hazri
├── scripts/                   run-backend, run-simulator (.sh and .ps1)
└── docs/
    ├── ARCHITECTURE.md        Mermaid component diagram, attendance sequence diagram, ER diagram
    ├── THREAT_MODEL.md        attacker story → defence → residual risk → how we detect it
    ├── SECURITY_LIMITS.md     honest "what we cannot stop"
    ├── SECURITY_CHECKLIST.md  ASVS-lite results
    ├── OOP_CONCEPTS.md        concept → file → explanation → analogy
    ├── VIVA_QA.md             40 likely viva questions with crisp answers (OOP, design, security, "why not just GPS?")
    ├── DEMO_SCRIPT.md         5-minute live demo + the attack demos to show the teacher
    ├── DEPLOYMENT.md          laptop on college Wi-Fi, HTTPS tunnel (cloudflared/ngrok), Docker, free cloud hosts, APK signing + how to read the signing-certificate SHA-256 for the allow-list
    ├── TESTING_ON_EMULATOR.md DEMO mode, mock locations, what an emulator cannot test
    ├── PRIVACY.md · DECISIONS.md · API.md (from OpenAPI) · test-vectors/
```

---

## 14. PHASED EXECUTION PLAN (commit after every phase; never proceed on red)

| Phase | Deliver | Exit criteria |
|---|---|---|
| 0 | Plan artifacts, repo scaffold, tooling, CI skeleton, `docs/DECISIONS.md` | Implementation Plan + Task List created; empty build passes |
| 1 `[MUST]` | **Core engine:** value objects, OTP strategies, rules, pipeline, risk scoring, rate limiter, bunk calculator, **SimulationMain** | core tests green; simulator prints Appendix D with the exact expected verdicts |
| 2 `[MUST]` | **Server foundation:** Flyway schema, entities, JWT auth, activation, RBAC, courses/roster, rooms, session lifecycle (State pattern), audit service | MockMvc tests for auth + RBAC + lifecycle green |
| 3 `[MUST]` | **Attendance + device security:** challenges, device binding (both attestation verifiers), signed-envelope verification, live endpoints, review/override, rate limiting, startup guards | full happy path + all attack tests green; walking skeleton works through Swagger/curl |
| 4 `[MUST]` / `[SHOULD]` | Reports (CSV must; XLSX/PDF should), scheduled jobs, retention, seed data, OpenAPI, Dockerfile + compose | export tests green; `docker compose up` works |
| 5 `[MUST]` | **Android foundation:** theme, navigation, networking, token store, login/activate, Keystore + attestation + binding wizard | `assembleDebug` OK; can log in and bind against the dev backend |
| 6 `[MUST]` | **Student flow:** active sessions, sensing (GPS / Wi-Fi / BLE), integrity flags, biometric signing, result UX, my attendance, bunk calculator | end-to-end against the dev backend (emulator in DEMO mode is fine) |
| 7 `[MUST]` | **Teacher flow:** courses/roster, start session + security meter, Present mode + BLE advertiser, live view, review/override, device approvals, exports | end-to-end teacher ↔ student on two devices/emulators |
| 8 `[SHOULD]` | Hindi strings, dark-mode polish, accessibility, empty/error states, room calibration, timetable, XLSX/PDF, CI green, all docs incl. VIVA_QA and DEMO_SCRIPT | docs complete; CI green |
| 9 `[COULD]` | Teacher TOTP 2FA, FCM push when a session opens (behind an interface), QR code as an alternative to typing the OTP, random mid-class re-verification ping, co-teacher UI, projector web page (`/present/{id}` with a short-lived display token) | each behind a feature flag, off by default, documented |

---

## 15. DEFINITION OF DONE & FINAL REPORT

**Done means:** every MUST implemented and verified · all gates in §12 passed · docs in §13 written · the README "Status" table lists every MUST/SHOULD/COULD as done / partial / skipped with a reason · no placeholder security code anywhere.

Finish with a **Walkthrough** artifact and a final message containing:
1. exactly how to run the backend, the simulator and the app (copy-paste commands);
2. demo credentials and activation codes (demo only);
3. the security posture in plain words — what is strongly protected, what is only detected, what is **not** stopped;
4. known limitations and anything skipped;
5. the three best next improvements.

Be honest. Do not claim "unhackable".

## 16. FIRST ACTION

Create the Implementation Plan and Task List from §14, then begin Phase 0.

---

## APPENDIX A — CONFIG KEYS & DEFAULTS (`application.yml`, typed and validated)

```yaml
hazri:
  security:
    mode: DEMO                  # DEMO = emulator-friendly, softer rules. STRICT = production rules (default under the prod profile)
    allow-credential-fallback: false
    jwt:
      access-ttl: 15m
      refresh-ttl: 30d
    otp:
      default-step-seconds: 30
      digits: 6
      max-wrong-attempts: 5
    challenge:
      ttl-seconds: 60
      min-dwell-millis: 2000
    geofence:
      default-radius-m: 50
      hard-reject-radius-m: 120
      anchor-max-accuracy-m: 50
      anchor-strong-accuracy-m: 30
      max-acceptable-accuracy-m: 50
      accuracy-cap-m: 25
      max-sample-age-ms: 15000
      min-samples: 3
      max-speed-mps: 8
    room-proof:
      ble:
        step-seconds: 30
        accept-previous-steps: 1
        min-rssi: -95
        scan-window-ms: 6000
      wifi:
        min-baseline-aps: 3
        pass-similarity: 0.35
        fail-similarity: 0.15
        max-scan-age-ms: 20000
    risk:
      flag-threshold: 40
      reject-threshold: 100
    attestation:
      allowed-package-name: com.xnacro.hazri
      allowed-signing-cert-sha256: []      # add the SHA-256 digest(s) of your debug/release signing certificate(s)
      max-os-patch-age-months: 12
      trust-anchors-path: classpath:attestation/roots/
    rate-limit:
      login-per-minute-per-ip: 10
      challenge-per-minute-per-user: 6
      attendance-per-minute-per-user: 6
  attendance:
    default-marking-window-minutes: 10
    default-late-after-minutes: 5
    defaulter-threshold-percent: 75
  privacy:
    raw-location-retention-days: 30
  zone: Asia/Kolkata
```

## APPENDIX B — RISK POINTS & REASON CODES

Points add up. **Flag at ≥ 40, reject at ≥ 100.** Values are STRICT; DEMO differences are in brackets.

| Signal | Points |
|---|---|
| GPS edge band (SOFT_FAIL) | +40 (only +10 if a room-level proof passed) |
| Median accuracy worse than `max-acceptable-accuracy-m` but inside the radius | +15 |
| `LOCATION_IMPLAUSIBLE` | +30 |
| Mock-location flag | HARD_FAIL [DEMO: +30] |
| Room-level result: provider `FAIL` | +60 |
| Room-level result: provider `UNAVAILABLE` (session expected it) | +60 [DEMO: +20] |
| Room-level result: Wi-Fi `WEAK` | +30 |
| Device credential used instead of strong biometric | +25 |
| Developer options or USB debugging on | +10 |
| Submitted sooner than `min-dwell-millis` after the challenge | +20 |
| 3+ wrong OTPs before success | +10 |
| Shared-IP cluster (≥ 5 different students from one non-allow-listed IP within 60 s) | +15 |
| OS security patch older than `max-os-patch-age-months` | +10 |
| Each recent rejection for this student in this session (max 3) | +10 |

| Reason code | Class | Retryable | Student hint (English) |
|---|---|---|---|
| `SESSION_NOT_OPEN`, `SESSION_CLOSED` | HARD | no | This class isn't taking attendance right now. |
| `NOT_ENROLLED` | HARD | no | You're not enrolled in this course. Please contact your teacher. |
| `OTP_INVALID` | HARD | yes, until lockout | That code didn't work. Check the current code and try again. |
| `OTP_LOCKED` | HARD | no | Too many tries. Please ask your teacher. |
| `CHALLENGE_INVALID`, `CHALLENGE_REUSED` | HARD | no | Something went wrong. Please start again. |
| `CHALLENGE_EXPIRED` | HARD | yes | That took too long. Please try again. |
| `SIGNATURE_INVALID` | HARD | no | We couldn't verify this request from your phone. |
| `DEVICE_NOT_BOUND`, `DEVICE_PENDING_APPROVAL`, `DEVICE_REVOKED` | HARD | no | This phone isn't registered for your account. |
| `ATTESTATION_FAILED` | HARD (binding) | no | This phone can't be verified as secure. |
| `BIOMETRIC_REQUIRED` | HARD | yes | Please confirm with your fingerprint or face. |
| `MOCK_LOCATION` | HARD (STRICT) | no | Turn off any fake-location apps and try again. |
| `LOCATION_INSUFFICIENT` | HARD | yes | We couldn't get a good location. Turn on high-accuracy location and try again. |
| `LOCATION_OUTSIDE` | HARD | no | You don't seem to be in the classroom. |
| `LOCATION_UNCERTAIN`, `LOCATION_IMPLAUSIBLE` | SOFT | — | (teacher sees it in the evidence summary) |
| `ROOM_PROOF_FAILED`, `ROOM_PROOF_UNAVAILABLE`, `ROOM_PROOF_WEAK` | SOFT | — | Turn on Bluetooth and Wi-Fi, sit inside the room and try again. |
| `TIMING_SUSPICIOUS`, `SHARED_IP_CLUSTER`, `DEV_OPTIONS_ON`, `OLD_OS_PATCH`, `RECENT_REJECTIONS` | SOFT | — | — |
| `RISK_TOO_HIGH` | HARD (aggregate) | no | We couldn't confirm you're in class. Please see your teacher. |
| `NEEDS_REVIEW` | info | — | Sent to your teacher for confirmation. |
| `RATE_LIMITED` | HARD | later | Too many attempts. Please wait a minute. |
| `ALREADY_MARKED` | info | — | You're already marked for this class. |
| `TEACHER_NOT_AT_ROOM` | HARD (teacher) | yes | You don't seem to be at this room. Move closer and try again. |

## APPENDIX C — FORMULAS

**Haversine** (R = 6 371 008.8 m): `a = sin²(Δφ/2) + cos φ1 · cos φ2 · sin²(Δλ/2)`, `d = 2R · atan2(√a, √(1−a))`. Validate latitude ∈ [−90, 90] and longitude ∈ [−180, 180] in the `GeoPoint` constructor.

**Attendance %** = (PRESENT + LATE + EXCUSED) ÷ (CLOSED sessions the student was enrolled for) × 100. `PENDING_REVIEW` is shown separately until resolved.

**Bunk / catch-up calculator** — integer maths only. T = held sessions, A = attended, P = threshold as an integer percent (default 75):
- If `100·A ≥ P·T`: classes you can still miss = `floor((100·A − P·T) / P)`.
- Else: classes you must attend in a row = `ceil((P·T − 100·A) / (100 − P))`. If P = 100 and A < T, report "not recoverable".
- Test cases: T=20, A=16, P=75 → can miss 1; T=20, A=12, P=75 → must attend 12 in a row.

## APPENDIX D — SIMULATION SCENARIOS (core tests + SimulationMain must print exactly these verdicts)

Setup: STRICT mode, default thresholds, session has BLE enabled, anchor = classroom, radius 50 m, hard-reject 120 m, attestation valid unless stated.

| # | Scenario | Expected verdict |
|---|---|---|
| 1 | Honest student inside the room, all proofs pass | `PRESENT`, risk 0 |
| 2 | Same, but after `lateAfter` and inside the window | `LATE`, risk 0 |
| 3 | Hostel student (~300 m away), genuine app, **correct OTP forwarded by a friend** | `REJECTED` — `LOCATION_OUTSIDE` |
| 4 | Hostel student with a mock-location app pointing at the classroom | `REJECTED` — `MOCK_LOCATION` |
| 5 | Hostel student, mock flag hidden, plausible jittered fake GPS at the classroom, BLE token not heard | `PENDING_REVIEW` — risk 60 (`ROOM_PROOF_FAILED`) |
| 6 | A friend logs into my account on his own phone | `REJECTED` — `DEVICE_NOT_BOUND` |
| 7 | Request signed with a different key, or payload edited after signing | `REJECTED` — `SIGNATURE_INVALID` |
| 8 | A captured valid request is replayed | `REJECTED` — `CHALLENGE_REUSED` |
| 9 | Five wrong OTPs in a row, then the correct one | `REJECTED` — `OTP_LOCKED` (teacher sees a lockout event) |
| 10 | OTP from two steps ago | `REJECTED` — `OTP_INVALID` |
| 11 | Student not enrolled in the course | `REJECTED` — `NOT_ENROLLED` |
| 12 | Marking after the session closed | `REJECTED` — `SESSION_CLOSED` |
| 13 | Indoor GPS drift: ~70 m from the anchor, BLE token heard | `PRESENT` — risk 10 |
| 14 | Same drift, BLE token not heard | `REJECTED` — `RISK_TOO_HIGH` (40 + 60 = 100) |
| 15 | Genuine student with Bluetooth switched off | `PENDING_REVIEW` — risk 60 (`ROOM_PROOF_UNAVAILABLE`) |
| 16 | Student submits twice | second call returns the same outcome plus `ALREADY_MARKED`; no duplicate row |
| 17 | Teacher starts a session from outside the room's geofence | refused — `TEACHER_NOT_AT_ROOM` |
| 18 | Otherwise-perfect submission 800 ms after the challenge was issued | `PRESENT` — risk 20 (`TIMING_SUSPICIOUS`) |
| 19 | DEMO mode: mock flag on an emulator, everything else perfect | `PRESENT` — risk 30 (evidence shows `MOCK_LOCATION`) |

---
*End of brief. Build it properly, test it honestly, and document what you could not do.*
