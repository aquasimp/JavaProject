# Hazri — Testing on Android Emulator vs Physical Devices

Android Emulators provide fast iteration for UI, authentication, Keystore EC signing, and geofencing, while hardware security features (`STRICT` attestation, TEE StrongBox, BLE peripheral advertising, Wi-Fi BSSID scanning) require physical devices or explicit `DEMO` mode configuration.

---

## 1. Feature Parity Matrix

| Capability | Android Emulator (`DEMO` profile) | Physical Android Device (`demo` or `prod`/`STRICT`) |
| :--- | :--- | :--- |
| **EC P-256 Keystore Signing** | Supported (Software/Simulated TEE) | Hardware TEE or StrongBox (`STRONG_BOX` / `TRUSTED_ENVIRONMENT`) |
| **Hardware Attestation (`STRICT`)** | **Fails** (no Google factory root keybox / verified boot) — **use `DEMO` server mode** | **Passes** when bootloader locked, official OS, and SHA-256 release cert pinned |
| **BiometricPrompt (`BIOMETRIC_STRONG`)** | Requires fingerprint enrolled in Extended Controls; PIN-only emulators work when server sets `hazri.security.allow-credential-fallback: true` (`demo` profile only, adds `+25` risk) | Enforces `BIOMETRIC_STRONG` (Fingerprint / Class 3 Face); credential fallback forbidden in `prod` |
| **GPS Geofence (`LocationCollector`)** | Simulated via Extended Controls -> Location or emulator console `geo fix <lng> <lat>` (`Fused` + `GPS_PROVIDER`) | Live GNSS + Wi-Fi/Cell fused location |
| **Wi-Fi BSSID Scan (`WifiScanner`)** | Typically empty or single virtual `AndroidWifi` AP (produces neutral/soft Wi-Fi note) | Scans nearby campus AP BSSIDs, hashes with server pepper, compares Jaccard overlap |
| **BLE Beacon (`BleAdvertiser` / `BleScanner`)** | Emulator virtual host lacks BLE GATT/Advertising radio (`BleScanStatus.UNAVAILABLE`) | Full BLE advertising (Teacher phone) + BLE scanning (Student phone) |
| **FLAG_SECURE Present Mode** | Enforced cleanly (`android screen capture` / screenshots return black/blocked) | Enforced cleanly against OS screenshots & screen recording |

---

## 2. Configuring Emulator Security & GPS for Demo Tests

### 2.1 Security Lock / Biometric on Emulator
- If the emulator has **no screen lock**, `DeviceSetupFragment` highlights `Screen Lock Protected: Missing` and lets you jump directly to **Open Security Settings** to set a PIN or fingerprint.
- If the emulator only has a **PIN** (no fingerprint enrolled), ensure the backend is started with `--spring.profiles.active=demo`, which enables `hazri.security.allow-credential-fallback: true` ONLY for dev/demo demos (`StartupSecurityGuard` blocks this flag in `prod`).
- To test strict `BIOMETRIC_STRONG` on an emulator: open **Settings -> Security -> Pixel Imprint / Fingerprint**, set PIN, then inject virtual touches via **Extended Controls (`...`) -> Fingerprint -> Touch sensor** (or `adb -e emu finger touch 1`).

### 2.2 Feeding GPS Coordinates to Match Seeded Room `LH-204`
Seeded room `LH-204` is anchored at **`lat = 24.9200, lng = 86.2200` (`radiusM = 50`)**.
1. **Android Studio Extended Controls (`...`) -> Location -> Single points:** enter Latitude `24.9200`, Longitude `86.2200`, click **Set Location** (repeat or nudge `0.00001` slightly while `Mark Attendance` collects `>= 3` fresh fixes within `5s`).
2. **CLI (`adb`):**
   ```powershell
   # Locate adb under Android SDK platform-tools if not on PATH:
   $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
   & $adb -s emulator-5554 emu geo fix 86.2200 24.9200
   ```
   *(Note: `geo fix` argument order is **`longitude latitude`**, NOT `latitude longitude`! On Windows emulators where `geo fix` does not update `FusedLocationProviderClient` continuously, toggling slightly in Extended Controls or running a small NMEA/console loop ensures fresh `LocationSample` timestamps under `15s`.)*

### 2.3 Networking (`10.0.2.2` vs `adb reverse`)
- Emulator default debug URL is **`http://10.0.2.2:8080/api/v1/`**, which maps directly to host `127.0.0.1:8080`.
- When testing on a **physical phone over USB**, run:
  ```powershell
  adb reverse tcp:8080 tcp:8080
  ```
  and set Debug Backend URL on `WelcomeAuthFragment` to `http://127.0.0.1:8080/api/v1/` (or set your machine's LAN IP when both devices share campus Wi-Fi — note Android release builds block cleartext `http://` unless behind HTTPS).

---

## 3. Useful Emulator Inspection Commands (Antigravity / Android CLI)

```powershell
# List AVDs & start headless emulator
android emulator list
android emulator start --headless gist_phone

# Capture screenshot / UI tree
android screen capture
android layout --no-idle
```

*(Note: Live Present Mode throws screenshot denial on `FLAG_SECURE`, which confirms anti-capture protection is active.)*
