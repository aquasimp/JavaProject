# Hazri — Java OOP Pillars, Patterns & Clean Code Guide

Hazri is engineered in pure Java (Java 21 on the backend and core verification engine; Java 17 on Android) so every architectural decision can be traced directly to core Object-Oriented Programming principles and standard GoF/enterprise patterns.

---

## 1. The Four OOP Pillars in Hazri

### 1.1 Encapsulation & Invariants
Domain objects hide mutable state behind immutable records, defensive validation in constructors, and explicit state-transition methods rather than public fields or unrestricted setters.

- **Value Objects (`java.lang.record`) in `hazri-core`:**
  - `GeoPoint`, `LocationSample`, `RiskScore`, `RoomProofResult`, `SessionConfig`, `SessionWindow`, `VerificationContext`, `VerificationDecision` (`com.xnacro.hazri.core.model.*`) enforce structural invariants upon construction (e.g., `RiskScore` clamps/tracks bounded additive penalties against flag `40` and reject `100` thresholds).
- **Entity Encapsulation in `hazri-server`:**
  - `User` (`com.xnacro.hazri.server.user.User`) guards account lockout (`failedLogins`, `lockedUntil`, `MAX_FAILED_LOGINS = 5`), credential updates (`activateWithPassword`), and status checks rather than exposing raw mutators for `passwordHash` or `failedLogins`.
  - `PipelineState` (`com.xnacro.hazri.core.rules.PipelineState`) encapsulates the accumulated risk score, reason codes, and evidence notes during a rule-chain evaluation.

### 1.2 Abstraction & Interfaces
Each security-sensitive or swappable subsystem is isolated behind an explicit Java interface so business workflows never hardcode vendor or environment details:

- `OtpStrategy` (`com.xnacro.hazri.core.otp.OtpStrategy`) — abstracts time-rotating vs. static OTP generation and constant-time validation (`currentCode`, `validUntil`, `verify`, `mode`).
- `VerificationRule` (`com.xnacro.hazri.core.rules.VerificationRule`) — uniform contract implemented by all anti-proxy checks in `VerificationPipeline`.
- `RoomProofProvider` (`com.xnacro.hazri.core.rules.RoomProofProvider`) — abstracts close-range physical room verification (`BleRoomProofProvider`, `WifiRoomProofProvider`).
- `DeviceAttestationVerifier` (`com.xnacro.hazri.server.device.DeviceAttestationVerifier`) — abstracts cryptographic Android Key Attestation verification (`STRICT`) from the gated emulator-friendly verifier (`DEMO`).
- `ReportExporter` (`com.xnacro.hazri.server.report.ReportExporter`) — uniform export interface across CSV, XLSX, and PDF formats.
- `AttendanceOperations` (`com.xnacro.hazri.server.attendance.AttendanceOperations`) — separates attendance business rules from cross-cutting audit logging.

### 1.3 Inheritance & Polymorphism
- **JPA Single-Table Inheritance (`User` hierarchy):**
  - Abstract base entity `User` (`@Inheritance(strategy = InheritanceType.SINGLE_TABLE)`, `@DiscriminatorColumn(name = "role")`) defines the shared identity/lockout lifecycle and declares `public abstract UserRole role();`.
  - Concrete subclasses `Student`, `Teacher`, and `Admin` (`com.xnacro.hazri.server.user.*`) store role-specific attributes (e.g., `rollNumber`, `batchLabel`, `employeeCode`, `department`) and implement `role()` polymorphically.
- **Sealed Algebraic Outcome Hierarchy (`Result` & `RuleOutcome`):**
  - `Result<T>` and `RuleOutcome` (`RuleOutcome.Pass`, `RuleOutcome.SoftFail`, `RuleOutcome.HardFail`) use Java 21 sealed interfaces/records so `switch` expressions exhaustively handle every verification outcome at compile time without default catch-alls masking bugs.
- **Domain Exception Hierarchy (`hazri-core`):**
  - Unchecked base `HazriException` specialized into `AuthorizationException`, `ConflictException`, `ValidationException`, and `VerificationException`, plus checked `HazriCheckedException` (`com.xnacro.hazri.core.exception.*`), mapped centrally by the server into RFC 7807 `ProblemDetail` responses with privacy-preserving `ReasonCode` enums.

---

## 2. Design Patterns Mapped to Code

| Pattern | Where Used | Concrete Classes | Why It Fits |
| :--- | :--- | :--- | :--- |
| **Strategy** | Classroom OTP generation & constant-time check | `OtpStrategy`, `RotatingOtpStrategy`, `StaticOtpStrategy` | Teachers can select `ROTATING` (15/30/60s TOTP-like HMAC-SHA256 window) or `STATIC` per session; `OtpRule` verifies without branching on math details. |
| **Strategy (Provider)** | Physical room presence proof | `RoomProofProvider`, `BleRoomProofProvider`, `WifiRoomProofProvider` | `RoomProofRule` composes BLE beacon proof and Wi-Fi BSSID Jaccard similarity cleanly based on session settings and room calibration. |
| **Chain of Responsibility** | Anti-proxy attendance decision engine | `VerificationPipeline` driving 10 ordered `VerificationRule` steps | Separates hard cryptographic/window/geofence rejections from cumulative risk scoring (`ChallengeRule` -> `SessionWindowRule` -> `OtpRule` -> `DeviceAndSignatureRule` -> `BiometricRule` -> `GpsLocationRule` -> `LocationSpoofRule` -> `RoomProofRule` -> `DwellTimingRule` -> soft cluster/integrity rules). |
| **Template Method** | Uniform rule applicability & evidence recording | `AbstractVerificationRule` (`evaluate` `final` method calling `isApplicable`, `doEvaluate`, `passEvidenceNote`) | Guarantees every concrete rule automatically attaches structured student/teacher-safe evidence strings without repeating boilerplate. |
| **Factory** | Creating OTP strategies, exporters, and selecting attestation verifier | `OtpStrategyFactory`, `ReportExporterFactory`, `AttestationVerifierConfig` | Centralizes runtime selection (e.g., `CSV` vs `XLSX` vs `PDF`, or `STRICT` vs `DEMO` verifier) without `switch` duplication across controllers. |
| **Decorator** | Tamper-evident attendance audit logging | `AuditedAttendanceService` (`@Primary`) wrapping `StandardAttendanceService` via `AttendanceOperations` | Keeps pure verification transaction orchestration separate from `AuditLog` emission for submissions, lockouts, pending reviews, and overrides. |
| **Builder** | Testable policy & pipeline context assembly | `VerificationPolicy.builder()` | Avoids telescoping constructors across 20+ security/geofence/BLE/Wi-Fi thresholds cleanly mapped from `HazriProperties`. |
| **Repository & MVVM + Manual DI** | Backend persistence & Android UI architecture | Spring Data JPA repositories + Android `StudentRepository`/`TeacherRepository`, `*ViewModel`, `AppContainer` | Eliminates third-party DI reflection overhead (`Dagger`/`Hilt` omitted intentionally), keeping Android cold start and viva traceability straightforward. |

---

## 3. Code Quality Practices Enforced

1. **Zero UI/Controller Business Logic:** Neither Spring `@RestController` classes nor Android `Fragment` classes compute geofence math, OTP HMACs, CSV escaping, or bunk formulas directly — those live in `hazri-core` and Android `domain/` (`BunkMath`, `SessionSecurityMeter`, `Validators`, `ReasonCodeMapper`).
2. **Constant-Time Secret Comparisons:** `ConstantTime.equals(...)` prevents timing side channels when checking OTPs or signatures.
3. **CSV Formula Injection Neutralization:** `CsvEscaper.escape(...)` neutralizes leading `=`, `+`, `-`, `@`, `\t`, `\r` cells across attendance and roster exports.
4. **No Kotlin / Minimal Boilerplate:** Entire Android client compiles purely with `javac` (`enableKotlin = false`), ViewBinding, Material 3, and Navigation Component.
