# CLAUDE.md

Guidance for Claude Code in this repository.

## Project

RustyDrive Mobile: Kotlin Multiplatform client for the self-hosted RustyDrive backend
(https://github.com/cvbutani/RustyDrive). Shared Kotlin logic (networking, auth, sync, transfers,
SQLDelight cache, state holders) in `shared/`; native UI per platform: Jetpack Compose in
`androidApp/`, SwiftUI in `iosApp/`. Android is published on Google Play; iOS is in App Store review.

Package prefix `com.sonicstarsolutions.rustyfiles` and bundle/application IDs are legacy names. Do not
rename them when touching display branding; the app name is RustyDrive.

## Map

- `shared/src/commonMain/kotlin/com/sonicstarsolutions/rustyfiles/shared/` — AppContainer (manual DI),
  auth, core, data, db, domain, network (Ktor client, ApiClient*), presentation, sync, transfers.
- `shared/src/commonTest/` — shared unit tests (fakes, Ktor MockEngine).
- `shared/src/androidHostTest/` — SQLDelight test on JDBC driver.
- `shared/src/{androidMain,iosMain}/` — platform token stores, settings stores, SQL drivers.
- `androidApp/` — Compose UI. `iosApp/` — hand-written Xcode project (SwiftUI).
- `openapi/openapi.json` — snapshot of backend contract. Source of truth is the backend repo
  (`RustyDrive/tests/fixtures/openapi.json`); refresh by copying it, never hand-edit.
- `docs/` — static site (GitHub Pages): home, privacy, support. Self-contained: local assets, strict
  CSP, no third-party requests or analytics.
- `WORKFLOWS.md` — versioning, CI/CD workflows, bumping, repository secrets/variables.
- `PRODUCT.md`, `DESIGN.md`, `design/` — product spec and Foundry design system docs.

## Commands

Windows: use `.\gradlew.bat` instead of `./gradlew`.

```bash
./gradlew :shared:testAndroidHostTest    # shared test suite (runs on Android host target)
./gradlew :androidApp:assembleDebug      # debug APK
./gradlew :androidApp:installDebug       # install on running emulator/device
./gradlew :shared:iosSimulatorArm64Test  # macOS only
open iosApp/iosApp.xcodeproj             # macOS only
```

Requires JDK 17+ (21 recommended, set `JAVA_HOME`) and Android SDK platform 37.1 via `ANDROID_HOME`
or untracked `local.properties`. iOS cannot build on Windows; CI builds it on a macOS runner.

## Conventions

- Commits follow Conventional Commits (`feat(scope):`, `fix(scope):`, `docs:`, `chore(release):`).
  Scopes often name platform or area: `ios`, `android`, `settings`, `readme`.
- Branches: `feat/...`, `fix/...`, `docs/...`, `chore/...`; PRs target `main`.
- Shared logic belongs in `shared/commonMain`; keep platform UI thin. State holders expose
  `StateFlow` (SwiftUI consumes via SKIE `AsyncSequence`).
- API errors use `AppResult`/`AppError`; network calls go through the `ApiClient` wrappers, not raw
  Ktor calls from UI.
- Never commit secrets, keystores, provisioning profiles or API keys. CI config lives in
  repository Actions secrets/variables (see `WORKFLOWS.md`).
- Versions live in `version.properties`; builds never bump it. Releases run through `bump.yml`
  (creates `v{VERSION_NAME}-{VERSION_CODE}` tag and calls `release.yml`).
- `openapi/openapi.json` must stay a verbatim copy of the backend snapshot.

## Behaviour notes

- Auth: user pastes server URL + `rf_` personal API token (created in the backend web UI at
  Settings → API Tokens). Token validated with `GET /api/fs` before persisting. Android stores it
  AES-GCM under Android Keystore; iOS in Keychain.
- Server URL: HTTPS recommended; plain `http://` allowed after an in-app "Connect without
  encryption?" confirmation. Android network security config permits cleartext to any host; iOS
  ATS exceptions allow only local/private ranges (`iosApp/iosApp/Info.plist`).
- Uploads use TUS 1.0.0 (8 MiB chunks, sha256); sync replays `/api/changes`; downloads stream to
  disk with Ktor; text saves send `If-Match` with the ETag (412 on conflict).
- Settings health uses public `GET /api/health`; servers without `version` show "Not reported".
- Docs and comments in files are prose (not chat shorthand). Keep README's Quick start consistent
  with app behaviour when changing login, install paths or endpoints.
