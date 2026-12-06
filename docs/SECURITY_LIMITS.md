# HAZRI Security Limits & Honest Assessment

**Hazri does not claim to be "unhackable".** Like any mobile-plus-cloud system, it raises the technical and social cost of proxy attendance while staying transparent about physical, OS, and hardware boundaries.

## 1. Relay Attacks Outside Radio Scope
- **Limitation:** A student in a lecture hall could theoretically share a live screen/video of the OTP, OR forward raw signed bytes if they somehow bypassed biometrics — Wait: even forwarding the OTP over WhatsApp fails **place proof** (`GpsLocationRule` + `RoomProofRule`) because the remote friend cannot easily observe the live 8-byte classroom BLE advertisement or campus GPS fixes inside a sealed Keystore envelope.
- **Residual Gap:** If a classmate inside the room *simultaneously* holds a second unlocked phone logged into an absent student's account (physical phone-muling inside the classroom), radio/GPS/BLE checks naturally see the classroom environment. Per-use `BiometricPrompt` + 1-device-per-account prevents borrowing without unlocked biometric consent, and teacher visual headcount remains the final check.

## 2. `DEMO` Mode vs. `STRICT` Mode
- **`DEMO` (`DevAttestationVerifier`)**: Checks EC public key well-formedness only. Intended exclusively for Android emulators, lab debugging, and student hardware without Google hardware attestation chains. Always badged in the Android toolbar banner (`DEMO Security Active`), and **forbidden under `--spring.profiles.active=prod` by `StartupSecurityGuard`**.
- **`STRICT` (`AndroidKeyAttestationVerifier`)**: Enforces X.509 path building against bundled Google Hardware Attestation root certificates, parses OID `1.3.6.1.4.1.11129.2.1.17`, requires TEE or StrongBox key/attestation security level, verifies challenge nonce equality, checks verified boot state (`GREEN`), and rejects software-only/unlocked-bootloader keys.

## 3. Emulator & Budget Phone Limitations
- **Missing Hardware StrongBox:** Older/budget Android devices (API 26–29) may have TEE instead of dedicated StrongBox; `KeystoreManager` transparently falls back from StrongBox to TEE (`StrongBoxUnavailableException`), and `AndroidKeyAttestationVerifier` accepts either TEE or StrongBox security level in `STRICT` mode.
- **Biometric Hardware Missing:** Under `application-demo.yml`, PIN/Pattern credential fallback is permitted (`allow-credential-fallback: true`) while applying an honest `+25` soft-risk penalty (`DEVICE_CREDENTIAL_USED`). Under `prod`, credential fallback is disabled (`StartupSecurityGuard` verifies `allow-credential-fallback == false`).
- **Emulator Radio Absence:** Android emulators lack physical Wi-Fi AP diversity and BLE hardware broadcasting/scanning radios; `BleScanner` degrades gracefully to `UNAVAILABLE` (not `FAILED`) so GPS + biometric + OTP flows remain verifiable without faking Bluetooth hits.

## 4. Environmental Noise & Privacy Trade-offs
- **GPS Multipath Indoors:** Concrete classrooms degrade horizontal accuracy; `GpsLocationRule` computes per-axis medians across 3–8 fixes, subtracts accuracy capped at `25 m`, and maps the outer `50 m–120 m` band to `PENDING_REVIEW` (`LOCATION_UNCERTAIN`) rather than immediate silent rejection.
- **Wi-Fi BSSID Hashing:** Client devices cannot perform MAC rotation protection against nearby routers, and Android throttles background Wi-Fi `startScan()`; Hazri only hashes server-side with `HAZRI_HASH_PEPPER` and treats cached recent OS scan results (`<= 20s` age via `wifi.max-scan-age-ms: 20000`) conservatively.
- **Play Integrity API:** Not bundled with live Google Play Console credentials in this self-contained repository; `IntegrityChecker` supplies advisory device flags inside the signed payload while server `STRICT` security anchors on verified Android Key Attestation hardware certificates.
