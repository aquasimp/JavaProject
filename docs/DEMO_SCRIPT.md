# Hazri — Live Demo & Viva Walkthrough Script

This 6-minute script demonstrates Hazri end-to-end against seeded university data (`demo` Spring profile).

---

## 1. Environment Startup Commands (PowerShell / Bash)

### 1.1 Run Independent Verification Simulator (Appendix D — 19 Scenarios)
```powershell
backend\mvnw.cmd -f backend\pom.xml -pl hazri-core test-compile exec:java "-Dexec.mainClass=com.xnacro.hazri.core.sim.SimulationMain"
```
**Expected output:** `HAZRI_SIM_SUMMARY total=19 passed=19 failed=0`

### 1.2 Start Spring Boot Backend (`demo` profile on port `8080`)
Package once so `hazri-core` is resolved into the executable JAR cleanly on Windows:
```powershell
backend\mvnw.cmd -f backend\pom.xml -pl hazri-server -am package -DskipTests
java -jar backend\hazri-server\target\hazri-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo
```
*(In Docker Compose with PostgreSQL 16 instead of local H2: `docker compose up -d --build` -> check `http://localhost:8080/actuator/health` -> `UP`.)*

### 1.3 Build & Install Android Debug APK
```powershell
android\gradlew.bat -p android testDebugUnitTest assembleDebug --no-daemon
```
Install `android\app\build\outputs\apk\debug\app-debug.apk` onto a physical device (USB debugging + reverse port `adb reverse tcp:8080 tcp:8080`, pointing Debug Backend URL to `http://127.0.0.1:8080/api/v1/`) or Android Emulator (default debug URL `http://10.0.2.2:8080/api/v1/`).

---

## 2. Seeded Demo Credentials (`demo` profile)

| Role | Identifier | Secret / Password | Activation Code | Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Admin** | `admin@hazri.edu.in` | `Admin@Hazri2026!` | — | System admin & device governance |
| **Teacher (Owner)** | `anita.sharma@hazri.edu.in` | `Teacher@Hazri2026!` | — | Owns `CS102` (OOPS with Java) |
| **Teacher (Co-Teacher)** | `rajesh.verma@hazri.edu.in` | `Teacher@Hazri2026!` | — | Co-teacher on `CS102` |
| **Student 1 (Seeded History)** | `26CSE001` (`26cse001@student.hazri.edu.in`) | *(Activate on tab)* | `HAZR0001` | 2/3 past sessions attended (`66.7%` — below 75% warning!) |
| **Students 2..29** | `26CSE002` .. `26CSE029` | *(Activate on tab)* | `HAZR0002` .. `HAZR0029` | Full 29-student `CS102` roster |
| **Pre-seeded Room** | `LH-204` | Center: `24.9200, 86.2200` | Radius: `50 m` | Seeded uncalibrated (`calibratedAt = null`) for live calibration demo |

---

## 3. Step-by-Step Live Walkthrough (5 Steps)

### Step A — Student Activation & Keystore Device Binding
1. Open Hazri on the **Student device/emulator** -> verify **DEMO Security Active** badge is shown cleanly.
2. Tap **Activate Student**, enter Roll No `26CSE001`, Code `HAZR0001`, and choose a password (e.g., `Student@Hazri2026!`).
3. On **Register Your Phone**, inspect hardware readiness checks (`Screen Lock Protected`, `Fingerprint / Face Enrolled`, `Android Keystore Ready`), tap **Bind This Device**.
4. **Point to note for evaluators:** On a hardware Android phone, `AndroidKeyStore` generates a non-exportable EC P-256 key with attestation challenge bound to Google's root CAs. On PIN-only emulators under `demo` mode (`hazri.security.allow-credential-fallback: true`), Hazri binds cleanly while scoring `+25` soft risk (`DEVICE_CREDENTIAL_USED`). First binding activates immediately (`ACTIVE`); binding a second phone enters `PENDING_REVIEW` until a teacher approves.

### Step B — Bunk Math & Weekly Timetable Check
1. On **My Classes (Student Home)**, observe `CS102` at `66.7%` (`2 / 3 classes`) with the red **Below 75% requirement** badge.
2. Toggle **Full Week** / **Today** on the Timetable section and swipe down to pull-to-refresh.
3. Open the **Attendance** tab -> `Bunk & Catch-Up Calculator` shows: *"Attend 1 class(es) in a row to reach 75%."* Explain `BunkCalculator` keeps `PENDING_REVIEW` excluded from `attended`.

### Step C — Teacher Starts Classroom Session & Present Mode
1. Sign out and sign in as **Dr. Anita Sharma** (`anita.sharma@hazri.edu.in` / `Teacher@Hazri2026!`). *(Alternatively use a second device/emulator simultaneously!)*
2. Tap **Calibrate Room** to demonstrate multi-sample GPS + Wi-Fi BSSID room calibration on `LH-204` (`24.9200, 86.2200`).
3. Open `CS102` -> tap **Start Session** -> choose room `LH-204`, `ROTATING` OTP (`60s` or `30s`), optionally capture location anchors (or feed room GPS fixes `24.9200, 86.2200`), note **Security Meter** (`HIGH`/`MEDIUM`/`LOW`) update dynamically, and tap **Open Session**.
4. Tap **Present Code Full-Screen** -> show the live 6-digit rotating OTP with countdown bar (`FLAG_SECURE` blocks Android screenshots on this view). Note the live BLE beacon status when BLE advertising is active on hardware.

### Step D — Student Submits Signed Attendance Proof
1. On the Student session (`26CSE001`), tap **Mark Attendance** under **Live Attendance Open**.
2. Set device/emulator GPS near `LH-204` (`24.9200, 86.2200`, e.g., via emulator Extended Controls -> Location or `geo fix 86.2200 24.9200`).
3. Enter the 6-digit rotating code, tap **Verify & Submit**:
   - Watches step timeline: Permissions -> Classroom GPS (>=3 fresh fixes) -> BLE/Wi-Fi room proof -> **BiometricPrompt** (unlocks EC P-256 Keystore key via `CryptoObject`) -> Server `VerificationPipeline`.
   - Observe outcome: either **Marked PRESENT** (when GPS + BLE/Wi-Fi + hardware biometric pass) or **Sent for Teacher Review (`PENDING_REVIEW`)** when emulator lacks campus Wi-Fi/BLE or uses credential fallback.

### Step E — Teacher Live Monitor, Review, Analytics & Exports
1. On **Live Session Monitor**, observe 3s ETag polling update live student counters (`Present`, `Late`, `Pending`, `Not Marked`) and filter pills.
2. Tap **Approve** on a `PENDING_REVIEW` entry -> watch `Present` increment immediately and audit log record the override.
3. Tap **Close** on the session -> navigate to **Analytics & Export** -> download `CSV` (formula-injection escaped), `XLSX` (Apache POI workbook), or `PDF` (OpenPDF formatted attendance sheet).
4. Optional quick demos: toggle **Switch Language (EN / हिन्दी)** on Profile or Teacher Home to demonstrate full Hindi UI translation; open **Profile & Privacy** to show 30-day raw GPS purge policy and peppered Wi-Fi hashing.
