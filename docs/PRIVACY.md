# Privacy & Data Protection Notice (DPDP-Aligned)

**Hazri** follows data minimization, purpose limitation, storage limitation, and transparent student consent principles inspired by India's Digital Personal Data Protection Act (DPDP) and academic privacy best practices.

## 1. What Signals Hazri Collects & When
- **Foreground-Only Collection:** Hazri does **not** request `ACCESS_BACKGROUND_LOCATION`. GPS fixes, nearby Wi-Fi BSSIDs, and BLE room beacon hits are read exclusively during the 4–5 second window after the student explicitly taps **Verify & Submit** (or teacher room calibration / session start).
- **In-App Disclosure:** Students view the plain-language notice and consent toggle on `Profile & Privacy` ([`StudentProfileFragment.java`](file:///android/app/src/main/java/com/xnacro/hazri/ui/student/StudentProfileFragment.java)).

## 2. Privacy-Preserving Storage & Hashing
- **Wi-Fi Router Fingerprints:** Raw Wi-Fi BSSID strings are never stored verbatim; the server computes HMAC/SHA-256 digests combined with `HAZRI_HASH_PEPPER` before persisting room baselines or comparing scans.
- **Anti-Oracle Student & Teacher Views:**
  - Students never see classroom latitude/longitude, geofence radius, or numeric risk thresholds (`ActiveStudentSessionResponse`, `MarkAttendanceResponse`).
  - Teachers inspecting `Live Session Monitor` see concise **evidence summaries** (e.g., `"GPS: OK · Biometric: PIN fallback"`) rather than raw student home/off-campus coordinates.

## 3. Data Retention & Automatic Purging
- **Raw GPS Samples (`attempt_location_samples`)**: Automatically purged after **30 days** (`hazri.retention.raw-location-days: 30`) via [`ScheduledMaintenanceJobs.java`](file:///backend/hazri-server/src/main/java/com/xnacro/hazri/server/config/ScheduledMaintenanceJobs.java) using a daily maintenance cron job (`0 0 3 * * *`).
- **Challenges & Expired Refresh Tokens:** Single-use challenges older than 1 day and expired refresh tokens older than 7 days are automatically deleted.
- **Attendance Records & Audit Chain:** Course attendance summaries (`attendance_records`) and tamper-evident `audit_log` records remain for academic semester grading and dispute resolution.

## 4. Correction & Redressal Workflow
- Students whose network or indoor multipath GPS triggers `PENDING_REVIEW` see a clear explanation in **Attendance** (`StudentAttendanceFragment`) and can request teacher verification in class.
- Teachers can approve `PENDING_REVIEW` attempts or apply a manual override requiring a mandatory written audit reason (`Decision Note`).
