# Hazri — Production & Campus Deployment Guide

Hazri deploys as a stateless Spring Boot REST API backed by PostgreSQL 16 (managed locally or via Docker Compose) behind any TLS reverse proxy (Caddy, Nginx, or Cloudflare Tunnel) plus a signed Android release APK.

---

## 1. Campus Network & TLS Topology

```
[Android Devices (Campus Wi-Fi / 4G)]
                 │  HTTPS (TLS 1.3)
                 ▼
   [Reverse Proxy: Caddy / Nginx / cloudflared]
       (Passes X-Forwarded-For, X-Forwarded-Proto)
                 │  HTTP :8080 (loopback / private Docker net)
                 ▼
      [hazri-server (Java 21, profile=prod)]
                 │  JDBC :5432
                 ▼
       [PostgreSQL 16 + Flyway V1/V2]
```

**Important reverse-proxy settings:**
- Server `server.forward-headers-strategy: framework` is configured in `application.yml` so Spring Boot honors `X-Forwarded-For` when rate-limiting logins and evaluating `SharedIpClusterRule`.
- Ensure TLS terminates cleanly at the proxy; Android `network_security_config.xml` restricts cleartext traffic exclusively to loopback/emulator (`127.0.0.1`, `10.0.2.2`, `localhost`) so production APKs enforce HTTPS unconditionally.

---

## 2. Production Startup Guard (`StartupSecurityGuard`)

When `SPRING_PROFILES_ACTIVE=prod` is active, `StartupSecurityGuard` refuses to start unless **all** of the following invariants pass:
1. `hazri.security.mode` MUST be `STRICT` (`DEMO` throws startup exception).
2. `hazri.security.allow-credential-fallback` MUST be `false`.
3. `HAZRI_JWT_SECRET`, `HAZRI_CRYPTO_MASTER_KEY` (valid Base64 32-byte AES key), and `HAZRI_HASH_PEPPER` MUST be set to strong non-default secrets.
4. `HAZRI_ALLOWED_SIGNING_CERT_SHA256` MUST contain at least one uppercase SHA-256 fingerprint of your release Android keystore signing certificate.
5. `classpath:attestation/roots/` (or configured `trustAnchorsPath`) MUST load valid Google X.509 attestation root CAs.

---

## 3. Generating Production Secrets

Generate distinct random secrets before creating `.env`:

```powershell
# PowerShell: 32-byte Base64 AES master key + JWT secret + Pepper
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Minimum 0 -Maximum 256 }))
```
Or with OpenSSL on Linux/macOS:
```bash
export HAZRI_JWT_SECRET="$(openssl rand -base64 48)"
export HAZRI_CRYPTO_MASTER_KEY="$(openssl rand -base64 32)"
export HAZRI_HASH_PEPPER="$(openssl rand -hex 32)"
```

Never commit `.env` or secret values to Git (`.gitignore` excludes `.env`, `keystore.jks`, `*.keystore`, `data/`).

---

## 4. Obtaining Android Release Signing Certificate SHA-256

Extract the uppercase colonless or colon-separated SHA-256 fingerprint from your Android release signing keystore (`keytool` or `apksigner`) to pin inside `HAZRI_ALLOWED_SIGNING_CERT_SHA256`:

```powershell
keytool -list -v -keystore release-keystore.jks -alias hazri-release
# Or verify directly on the signed APK/AAB:
apksigner verify --print-certs android\app\build\outputs\apk\release\app-release.apk
```
Copy the SHA-256 hex digest (uppercase, 64 hex chars without spaces) and configure:
```env
HAZRI_ALLOWED_SIGNING_CERT_SHA256=AB12CD34...
```
If using Play App Signing, use the **App signing key certificate** SHA-256 from Play Console rather than only the upload key!

---

## 5. Refreshing Google Hardware Attestation Root CAs

Hardware Key Attestation trust anchors live under:
`backend/hazri-server/src/main/resources/attestation/roots/`
- `google_rsa_root.pem` — Google Hardware Attestation Root (RSA-4096)
- `google_ec_p384_root.pem` — Google Remote Key Provisioning Root (EC P-384)

Before production releases or upon Google key rotation, compare against Google's official endpoints (`https://android.googleapis.com/attestation/root` and revocation status feed `https://android.googleapis.com/attestation/status`) as documented in `attestation/roots/README.txt`.

---

## 6. Deploying with Docker Compose (PostgreSQL 16 + Non-Root App Container)

1. Copy `.env.example` to `.env` and set production credentials (`SPRING_PROFILES_ACTIVE=prod`, `HAZRI_SECURITY_MODE=STRICT`, `POSTGRES_PASSWORD`, secrets, `HAZRI_ALLOWED_SIGNING_CERT_SHA256`).
2. Set `HAZRI_CORS_ALLOWED_ORIGINS` if serving an admin/projector web origin (empty by default).
3. Build and start containers:
```powershell
docker compose up -d --build
```
4. Verify database migrations & container health:
```powershell
docker compose ps
curl.exe -fsS http://localhost:8080/actuator/health
```
5. `backend/hazri-server/Dockerfile` runs a multi-stage Maven -> Temurin 21 JRE image under an unprivileged non-root `hazri` user, binds PostgreSQL privately inside the Compose network (`expose: "5432"`), and runs Flyway migrations automatically on boot.

---

## 7. Building Signed Android Release APK

Configure `HAZRI_RELEASE_API_BASE_URL=https://hazri.yourcollege.edu/api/v1/` (via `gradle.properties` or `-PHAZRI_RELEASE_API_BASE_URL=...`) and release signing config, then run:
```powershell
android\gradlew.bat -p android assembleRelease --no-daemon
```
Note that `BuildConfig.DEMO_MODE` stays `false` in release builds, disabling the debug backend URL override field on `WelcomeAuthFragment`.

---

## 8. Deploying to Vercel (Container Runtime + Neon Postgres + Vercel Blob APK)

Hazri deploys to Vercel using Vercel's Container Runtime (`Dockerfile.vercel` + `vercel.json` `"framework": "container"`), serverless PostgreSQL via Neon (`hazri-db`), and Vercel Blob (`hazri-apk`) for direct mobile APK downloads above the 4.5 MB Vercel Function response cap:

- **Live Web Portal & API:** `https://hazri-attendance-eight.vercel.app`
- **Public Metadata Endpoint:** `https://hazri-attendance-eight.vercel.app/api/v1/public/meta`
- **Health Check:** `https://hazri-attendance-eight.vercel.app/actuator/health`
- **Swagger UI (`demo` profile):** `https://hazri-attendance-eight.vercel.app/swagger-ui/index.html`
- **Android APK (Vercel Blob CDN):** `https://7lb26ilimf9nuh7c.public.blob.vercel-storage.com/hazri-demo-0.1.0.apk`

### Required Vercel Configuration & Environment Variables

- `PORT=8080` (non-root container `USER hazri` listens on `$PORT`)
- `SPRING_PROFILES_ACTIVE=demo,vercel` (or `prod,vercel` when strict Play Integrity roots + release cert fingerprints are configured)
- `DATABASE_URL` & `DATABASE_URL_UNPOOLED` (automatically injected by Vercel Neon integration and translated to `jdbc:postgresql://...` for Hibernate and Flyway by `DatabaseUrlEnvironmentPostProcessor`)
- `HAZRI_JWT_SECRET`, `HAZRI_CRYPTO_MASTER_KEY`, `HAZRI_HASH_PEPPER` (sensitive random production secrets)
- `HAZRI_APK_DOWNLOAD_URL`, `HAZRI_APK_SHA256`, `HAZRI_APK_VERSION`, `HAZRI_APK_SIZE_BYTES` (public portal metadata for `/` and `/api/v1/public/meta`)

### Rebuilding & Updating the Live Deployment

```powershell
# 1. Build APK pointing to live backend and upload to public Vercel Blob store
Set-Location android
.\gradlew.bat testDebugUnitTest assembleDebug "-PHAZRI_DEBUG_API_BASE_URL=https://hazri-attendance-eight.vercel.app/api/v1/" --no-daemon
Set-Location ..
vercel blob put android\app\build\outputs\apk\debug\app-debug.apk --access public --pathname hazri-demo-0.1.0.apk --content-type application/vnd.android.package-archive --allow-overwrite true --non-interactive

# 2. Deploy updated Spring Boot container
vercel deploy --prod --yes --non-interactive
```
