# Engineering Decisions Log (`DECISIONS.md`)

This log records every architectural, dependency, and security trade-off made while building **Hazri** (`decision · alternatives · reason`).

---

### D-001: Spring Boot 4.2.0 LTS/Current Stable & Jackson 3 (`tools.jackson.*`)
- **Decision:** Use Spring Boot `4.2.0` (verified latest stable from `https://start.spring.io/metadata/client` and Maven Central) with Java 21 LTS, Flyway `12.11.0`, Hibernate `7.4.15.Final`, Spring Security `7`, Jackson `3.1.8` (`tools.jackson.databind.*`), and `springdoc-openapi-starter-webmvc-ui:3.2.1`.
- **Alternatives:** Pinning older Spring Boot `3.4.x` / `3.5.x` with Jackson 2.
- **Reason:** §0 rule 5 requires using the latest stable versions from official sources. `start.spring.io` defaults to `4.2.0` and `springdoc-openapi:3.2.1` specifically targets Spring Boot `4.2.0`, giving first-class Java 21, modern Spring Security 7 defaults, and clean modular starters without deprecated APIs.

### D-002: Zero-Dependency Pure-Java `hazri-core`
- **Decision:** `backend/pom.xml` imports `org.springframework.boot:spring-boot-dependencies:4.2.0` in `<dependencyManagement>` instead of inheriting `spring-boot-starter-parent` directly for `hazri-core`. `hazri-core` declares **zero** compile-scope external dependencies (only `junit-jupiter` and `assertj-core` in `test` scope).
- **Alternatives:** Adding Jackson or Guava to `hazri-core`, or letting `hazri-core` inherit Spring dependencies.
- **Reason:** Strictly enforces §9 ("`hazri-core` has *zero* dependencies on Spring, JPA or Android") so the core verification engine, math, crypto signature check (`java.security`), rate limiter, and `SimulationMain` can be audited, tested, and explained independently in a Java OOPS viva.

### D-003: JWT Signing & Verification via Spring Security OAuth2 Resource Server (Nimbus)
- **Decision:** Use `spring-boot-starter-security-oauth2-resource-server` (`NimbusJwtEncoder` / `NimbusJwtDecoder` with HMAC-SHA256 using an env-configured >=256-bit secret) for stateless 15-minute access tokens, paired with opaque cryptographically random 30-day refresh tokens stored hashed (SHA-256 + pepper) in `refresh_tokens`.
- **Alternatives:** Adding `jjwt` as an extra third-party dependency.
- **Reason:** Nimbus JOSE+JWT is natively managed and integrated by Spring Security 7 (`spring-boot-starter-security-oauth2-resource-server`), avoids redundant JWT parsing stacks, enforces strict algorithm validation, and keeps refresh tokens revocable with reuse detection.

### D-004: Android Gradle Plugin `9.5.3` + Gradle `9.7.1` in Pure Java Mode
- **Decision:** Use AGP `9.5.3` with Gradle `9.7.1`, `compileSdk = 37` (Android 17), `targetSdk = 36`, `minSdk = 26`, Java 17 source/target compatibility, and `enableKotlin = false` in `app/build.gradle`.
- **Alternatives:** AGP 8.x, `compileSdk = 36` with older library versions, or deprecated `android.builtInKotlin=false`.
- **Reason:** §3 mandates latest stable Gradle + AGP (`9.5.3` / `9.7.1` verified on Google Maven) and pure Java (`no Kotlin, no Compose`). Current stable `androidx.biometric:1.4.0`, `androidx.core:1.19.1`, and `okhttp:5.5.1` require `compileSdk >= 37`, which is satisfied by Android 17 (`android-37.0`). Per-module `enableKotlin = false` replaces the deprecated global `android.builtInKotlin=false` flag.

### D-005: Official Build Wrappers (`mvnw` & `gradlew`) Checked Into Repository
- **Decision:** Include Maven Wrapper `3.9.9` (`backend/mvnw`, `backend/mvnw.cmd`) and Gradle Wrapper `9.7.1` (`android/gradlew`, `android/gradlew.bat`) in version control.
- **Alternatives:** Requiring global `mvn` and `gradle` installations.
- **Reason:** Guarantees reproducible builds in CI and on fresh developer machines (including this workspace where global `mvn`/`gradle` are not on `PATH`).

### D-006: Single-Repo Initialization at Workspace Root on `main`
- **Decision:** Initialized Git directly inside `c:\Users\anura\Downloads\Java Project` on branch `main` with remote `origin = https://github.com/aquasimp/JavaProject.git` (verified empty remote repository prior to initialization).
- **Alternatives:** Cloning into a nested folder.
- **Reason:** Matches the mandatory GitHub workspace rule that `Java Project` itself is the repository root and preserves the attached `HAZRI_PROMPT.md` at root as specified in §13.

### D-007: OpenPDF `3.0.7` for Java 21 LTS Compatibility
- **Decision:** Pin `com.github.librepdf:openpdf` to `3.0.7` (with package `org.openpdf.text.*`) instead of `4.0.0`.
- **Alternatives:** Using OpenPDF `4.0.0` (which targets Java 25 bytecode version 69.0) or switching to a different PDF library.
- **Reason:** `openpdf:4.0.0` compiles to classfile version 69.0 (Java 25), which is incompatible with our fixed Java 21 LTS toolchain (classfile 65.0). `3.0.7` is the latest Java-21-compatible stable release of OpenPDF.

### D-008: Demo Profile PIN-Fallback Permission Guarded by `StartupSecurityGuard`
- **Decision:** Allow PIN/pattern device-credential fallback (`hazri.security.allow-credential-fallback: true`) exclusively inside `application-demo.yml`, keeping both `application.yml` (default) and `application-prod.yml` strictly `false`, enforced by `StartupSecurityGuard` under the `prod` profile.
- **Alternatives:** Requiring hardware biometric enrollment on every developer emulator.
- **Reason:** Standard Android emulators and low-cost student lab phones may lack a hardware fingerprint sensor during evaluation; `BiometricRule` still levies an honest `+25` soft-risk penalty (`DEVICE_CREDENTIAL_USED`), and `StartupSecurityGuard` refuses production boot if enabled.

### D-009: Dual Foreground GPS Collection (`FusedLocationProviderClient` + `LocationManager.GPS_PROVIDER`)
- **Decision:** Register temporary foreground listeners on both Google Play Services `FusedLocationProviderClient` and Android `LocationManager.GPS_PROVIDER` inside `LocationCollector`, collecting up to 5 genuine fixes within 4.2 seconds.
- **Alternatives:** Relying solely on `FusedLocationProviderClient`, which coalesces stationary/mocked GNSS updates past 4 seconds on some devices and emulators.
- **Reason:** Delivers genuine OS location samples promptly inside lecture halls without fabricating synthetic duplicates (which `LocationSpoofRule` properly flags).
