# HAZRI REST API Reference (`/api/v1`)

Generated and verified against the running OpenAPI schema exported to [`openapi.json`](file:///docs/openapi.json) (`springdoc-openapi 3.2.1` on `/v3/api-docs`).

All error responses conform to RFC 9457 `application/problem+json` with `code`, `detail`, `traceId`, and student-safe messaging. Bearer endpoints require `Authorization: Bearer <accessToken>` unless marked public.

---

## Authentication & User Profile (`/api/v1/auth`, `/api/v1/me`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/auth/activate` | Public | Activate a pre-enrolled student account with `rollNo`, one-time `activationCode`, and `newPassword` (>=10 chars). Returns access + refresh JWT pair. |
| `POST` | `/api/v1/auth/login` | Public | Authenticate Student, Teacher, or Admin via email or roll number + password (+ optional `deviceKeyId`). Lockout after 5 bad attempts. |
| `POST` | `/api/v1/auth/refresh` | Public | Rotate opaque refresh token; revokes entire token family if reuse is detected. |
| `POST` | `/api/v1/auth/logout` | Authenticated | Revoke the provided refresh token family. |
| `GET` | `/api/v1/me` | Authenticated | Return current `UserProfile` (`id`, `role`, `fullName`, `email`, `rollNo`, `employeeId`, `deviceKeyId`). |

---

## Hardware Device Attestation (`/api/v1/devices`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/devices/challenge` | `STUDENT` | Issue single-use 5-minute nonce challenge for `AndroidKeyStore.setAttestationChallenge()`. |
| `POST` | `/api/v1/devices/bind` | `STUDENT` | Verify X.509 attestation chain (`STRICT` Google roots or `DEMO`), store public key; auto-`ACTIVE` for first device, `PENDING` for subsequent device change. |
| `GET` | `/api/v1/devices/me` | `STUDENT` | Inspect active or latest bound device status (`NONE`, `ACTIVE`, `PENDING`, `REVOKED`, `REJECTED`) and trust level. |
| `GET` | `/api/v1/devices/pending` | `TEACHER`, `ADMIN` | List pending device-change requests for courses owned/co-taught by teacher (or all for Admin). |
| `POST` | `/api/v1/devices/{id}/approve` | `TEACHER`, `ADMIN` | Approve pending device binding and automatically revoke any prior `ACTIVE` binding. |
| `POST` | `/api/v1/devices/{id}/reject` | `TEACHER`, `ADMIN` | Reject pending device binding request. |

---

## Courses, Rosters, Rooms & Timetable (`/api/v1/courses`, `/api/v1/rooms`, `/api/v1/timetable`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `GET` | `/api/v1/courses` | Authenticated | List enrolled courses (`STUDENT`), owned/co-taught courses (`TEACHER`), or all (`ADMIN`). |
| `POST` | `/api/v1/courses` | `TEACHER`, `ADMIN` | Create a new course (`code`, `name`, `term`, `batchLabel`). |
| `GET` | `/api/v1/courses/{id}` | Authenticated | Fetch single course metadata (enrolled or teacher/admin only). |
| `GET` | `/api/v1/courses/{id}/roster` | `TEACHER`, `ADMIN` | Inspect course roster entries and student account activation statuses. |
| `POST` | `/api/v1/courses/{id}/students` | `TEACHER`, `ADMIN` | Enroll student by `rollNo`, `fullName`, `email` and generate one-time activation code if new. |
| `POST` | `/api/v1/courses/{id}/roster/import` | `TEACHER`, `ADMIN` | Bulk CSV roster import returning processed student count and activation codes. |
| `GET` | `/api/v1/courses/{courseId}/sessions` | `TEACHER`, `ADMIN` | List historical and open sessions for a course. |
| `GET` | `/api/v1/timetable/me` | Authenticated | Weekly timetable slots filtered to the authenticated user's courses. |
| `POST` | `/api/v1/courses/{courseId}/timetable` | `TEACHER`, `ADMIN` | Add a weekly timetable slot (`dayOfWeek`, `startTime`, `endTime`, `roomId`). |
| `GET` | `/api/v1/rooms` | `TEACHER`, `ADMIN` | List classrooms and Wi-Fi baseline calibration metadata. |
| `POST` | `/api/v1/rooms` | `TEACHER`, `ADMIN` | Create a classroom record (`name`, `building`, `centerLat`, `centerLng`, `radiusM`). |
| `POST` | `/api/v1/rooms/{id}/calibrate` | `TEACHER`, `ADMIN` | Calibrate room centroid and peppered SHA-256 Wi-Fi baseline from multi-sample GPS & BSSID scans. |

---

## Class Sessions & Live Attendance (`/api/v1/sessions`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/sessions` | `TEACHER`, `ADMIN` | Open an attendance session (`ROTATING`/`STATIC`, `15`/`30`/`60`s step, room or ad-hoc GPS/Wi-Fi anchor, optional BLE beacon). Evaluates `SessionSecurityEvaluator` (`HIGH`/`MEDIUM`/`LOW`). |
| `GET` | `/api/v1/sessions/active` | `STUDENT` | List currently `OPEN` sessions for the student's enrolled courses (anti-oracle: omits coords/radii). |
| `GET` | `/api/v1/sessions/{id}` | `TEACHER`, `ADMIN` | Inspect full teacher session details. |
| `GET` | `/api/v1/sessions/{id}/live-secrets` | `TEACHER`, `ADMIN` | Fetch current rotating 6-digit OTP, countdown expiry, and 8-byte BLE beacon token for Present Mode (`Cache-Control: no-store`). |
| `GET` | `/api/v1/sessions/{id}/live` | `TEACHER`, `ADMIN` | Live session monitor supporting `ETag` / `If-None-Match` (`304 Not Modified`) polling with roster counts, evidence summaries, and `PENDING_REVIEW` queue. |
| `POST` | `/api/v1/sessions/{id}/extend` | `TEACHER`, `ADMIN` | Extend active session closing time by `1..60` minutes. |
| `POST` | `/api/v1/sessions/{id}/close` | `TEACHER`, `ADMIN` | Close open session and finalize all `NOT_MARKED` students as `ABSENT`. |
| `POST` | `/api/v1/sessions/{id}/cancel` | `TEACHER`, `ADMIN` | Cancel session (excluded from attendance denominators). |
| `POST` | `/api/v1/sessions/{id}/regenerate-static` | `TEACHER`, `ADMIN` | Rotate static OTP code mid-session. |
| `POST` | `/api/v1/sessions/{id}/attendance/challenge` | `STUDENT` | Issue single-use 60-second challenge nonce & sensor requirements for marking attendance. |
| `POST` | `/api/v1/sessions/{id}/attendance` | `STUDENT` | Submit Base64URL-encoded `SignedAttendancePayload` + DER ECDSA signature envelope for 10-layer verification (`PRESENT`, `LATE`, `PENDING_REVIEW`, `REJECTED`). |
| `POST` | `/api/v1/sessions/{id}/records/{studentId}/review` | `TEACHER`, `ADMIN` | Approve or reject a `PENDING_REVIEW` attempt with optional teacher note. |
| `POST` | `/api/v1/sessions/{id}/records/{studentId}/override` | `TEACHER`, `ADMIN` | Manually override a student's status (`PRESENT`, `LATE`, `EXCUSED`, `ABSENT`) with mandatory audit reason (`3..500` chars). |

---

## Analytics & Exports (`/api/v1/reports`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `GET` | `/api/v1/reports/students/me` | `STUDENT` | Course-wise attendance percentages, `<75%` warnings, and session history. |
| `GET` | `/api/v1/reports/students/me/bunk-calculator` | `STUDENT` | Server-computed safe bunks (`classesCanMiss`) or consecutive classes required (`classesMustAttend`) for `courseId`. |
| `GET` | `/api/v1/reports/courses/{id}/summary` | `TEACHER`, `ADMIN` | Course attendance trend and per-student stats including defaulter flags. |
| `GET` | `/api/v1/reports/courses/{id}/defaulters` | `TEACHER`, `ADMIN` | Filtered defaulter list below optional `threshold` (default `75`). |
| `GET` | `/api/v1/reports/courses/{id}/export` | `TEACHER`, `ADMIN` | Download course report in `format=csv` (formula-injection escaped), `xlsx` (Apache POI), or `pdf` (OpenPDF). |

---

## Administration & Audit (`/api/v1/admin`)

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/admin/users/import` | `ADMIN` | Bulk-create faculty or admin user accounts. |
| `GET` | `/api/v1/admin/settings` | `ADMIN` | Read active server security policy (`STRICT`/`DEMO`, thresholds). |
| `PUT` | `/api/v1/admin/settings` | `ADMIN` | Update persisted policy overrides. |
| `GET` | `/api/v1/admin/audit` | `ADMIN` | Inspect newest hash-chained security audit events. |
| `GET` | `/api/v1/admin/audit/verify` | `ADMIN` | Recompute entire SHA-256 `audit_log` hash chain and report integrity pass/break index. |

---

## Feature-Flagged Optional Endpoints (`hazri.features.*`, all `false` by default)

When disabled (default), these endpoints return `404` / deny anonymous access cleanly.

| Method | Path | Flag (`hazri.features.*`) | Roles | Purpose |
|---|---|---|---|---|
| `GET`/`POST`/`DELETE` | `/api/v1/courses/{id}/co-teachers` (`/{teacherId}`) | `co-teacher-management-enabled` | `TEACHER` owner / `ADMIN` | List, add, or remove course co-teachers. |
| `GET` | `/api/v1/sessions/{id}/qr-payload` | `qr-otp-enabled` | `TEACHER`, `ADMIN` | Returns `hazri://attend?s=<id>&c=<otp>` payload (`no-store`). |
| `POST` | `/api/v1/sessions/{id}/projector-token` | `projector-mode-enabled` | `TEACHER`, `ADMIN` | Issues short-lived signed token (`<= 15m`) for `/present/{id}`. |
| `GET` | `/present/{id}?token=...` & `/present/{id}/otp` | `projector-mode-enabled` | Signed token | Classroom display HTML + live rotating OTP JSON (`no-store`). |
| `POST` | `/api/v1/auth/totp/{setup,enable,disable}` | `teacher-totp-enabled` | `TEACHER` | RFC 6238 HMAC-SHA1 TOTP 2FA setup/enable/disable (`totpCode` checked at `/auth/login`). |
