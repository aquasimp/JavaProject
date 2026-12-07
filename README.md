# Hazri

A classroom attendance project with an Android client and a Java verification engine. A teacher opens a class session. A student submits attendance evidence, and the server records a decision that a teacher can review. Uncertain indoor location readings can go to manual review.

## Run the seeded backend

Use JDK 21. From `backend/`:

```bash
./mvnw verify
java -jar hazri-server/target/hazri-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo
```

On Windows, use `.\mvnw.cmd verify`. Open the [local API explorer](http://localhost:8080/swagger-ui/index.html). The [demo walkthrough](docs/DEMO_SCRIPT.md) includes the seeded accounts, class and room, with steps for both teacher and student.

## Connect a phone or emulator

Build the Android client from `android/` with `./gradlew testDebugUnitTest assembleDebug` (Windows: `.\gradlew.bat testDebugUnitTest assembleDebug`). An Android emulator reaches the host backend at `http://10.0.2.2:8080/api/v1/`. The [emulator guide](docs/TESTING_ON_EMULATOR.md) covers physical-device routing and the signals an emulator can supply.

## Where the decisions live

| Module | Responsibility |
| --- | --- |
| [hazri-core](backend/hazri-core/) | Pure Java policies for session verification, OTPs, location and Wi-Fi evidence. Includes a simulator for exercising the rules. |
| [hazri-server](backend/hazri-server/) | Spring Boot REST API, storage, audit events and exports. The demo uses a local database. |
| [Android](android/) | Session capture, device credentials and the student and teacher interfaces. |

Demo attestation supports a classroom walkthrough. Strict attestation needs compatible Android hardware. Proximity evidence can be ambiguous indoors, and an accepted device cannot independently establish who is holding it. The [security limits](docs/SECURITY_LIMITS.md) and [privacy notes](docs/PRIVACY.md) document those boundaries.

[Architecture](docs/ARCHITECTURE.md) · [Deployment](docs/DEPLOYMENT.md) · [OOP examples](docs/OOP_CONCEPTS.md) · [Viva questions](docs/VIVA_QA.md)
