# RustyDrive

Kotlin Multiplatform mobile client for the RustyDrive backend: **shared Kotlin logic** (networking,
auth, sync, transfers, storage, state holders) with **native UI** -- Jetpack Compose on Android and
SwiftUI on iOS. This repository is a separate project from the RustyDrive backend repo.

<a href="https://play.google.com/store/apps/details?id=com.sonicstarsolutions.rustyfiles.app"><img src="docs/assets/google-play-badge.png" alt="Get it on Google Play" width="194" height="75"></a>

<sub>Google Play and the Google Play logo are trademarks of Google LLC.</sub>

App Store: Pending Approval.

## Quick start

RustyDrive Mobile is a client only: it needs a running RustyDrive server to connect to. Four steps.

### 1. Run the RustyDrive server

Set up the backend from the [RustyDrive repository](https://github.com/cvbutani/RustyDrive) and make
it reachable from your phone over HTTPS (for example `https://drive.example.com`) or plain HTTP on
your local network. HTTPS is recommended. The app expects the plain server base URL, with no path
suffix. An `http://` address works after an "Connect without encryption?" confirmation.

### 2. Create an API token

Sign in to the RustyDrive web UI and open **Settings → API Tokens**. Create a personal token (it
starts with `rf_...`) and copy it. The app checks the token with `GET /api/fs` before it saves the
session; no username or password is stored on the device.

### 3. Install the app

- **Android:** install from [Google Play](https://play.google.com/store/apps/details?id=com.sonicstarsolutions.rustyfiles.app).
  For a sideloaded build, download the `rustydrive-android-apk` artifact from the latest release run
  in the repository's **Actions** tab (sign-in to GitHub required), or build locally with
  `./gradlew :androidApp:assembleDebug` (see [Build and test](#build-and-test)).
- **iOS:** App Store release is pending approval. Until it is live, testing builds are distributed
  through TestFlight by the release workflow; the signed IPA is also available as the
  `rustydrive-ios-ipa` artifact on a release run.

### 4. Connect

On the **Connect** screen, enter the server URL and paste the API token, then tap **Connect**.
After the first sync, **Settings** shows a server health row backed by the public `GET /api/health`
endpoint (no token needed): healthy or degraded status, database connectivity and the reported
server version. Update checks compare the app against that server version.

### Backend integration checklist

- Server reachable from the device over HTTPS (recommended) or HTTP. With HTTPS the certificate
  must be trusted by the OS (no self-signed certs unless installed as a user CA). With HTTP the app
  asks to "Connect without encryption?". Android permits cleartext to any host; iOS permits it
  only for private and local addresses (see the ATS exceptions in `iosApp/iosApp/Info.plist`).
- Backend implements the endpoints the client uses: `GET /api/fs`, `GET /api/changes`,
  `GET /api/tus` (TUS 1.0.0 uploads) and `GET /api/health`; the contract snapshot the client is
  built against is in [`openapi/openapi.json`](openapi/openapi.json).
- `GET /api/health` reports `version` so Settings can show the server version and update status;
  older servers without it show "Not reported".
- Local development networking (emulator, `adb reverse`, cleartext hosts): see
  [Emulator networking](#emulator-networking).

## Status

| Area | Android | iOS |
| --- | --- | --- |
| Phase 0 scaffold | built | compiles in CI |
| Phase 1 auth + secure token storage | built | Keychain (Swift), compiles in CI |
| Phase 2 browsing, search, editor, image preview, download | built | compiles in CI |
| Phase 3 SQLDelight cache + delta sync + background sync | built | BGTaskScheduler, compiles in CI |
| Phase 4 resumable TUS uploads | built | UI compiles in CI |
| Phase 6 trash / versions / favorites / recent | built | UI compiles in CI |
| File actions (new folder, rename, delete), archives, stats, media playback | built | compiles in CI |

Windows/Android verification: `:shared:testAndroidHostTest` passes the shared test suite and
`:androidApp:assembleDebug` produces an APK. iOS cannot be built on the Windows development machine;
the release workflow builds it on a macOS runner. A successful build does not verify runtime behaviour.

## Privacy, support and store pages

The public RustyDrive pages are static HTML in `docs/` and are published with GitHub Pages (project site):

- Home: https://cvbutani.github.io/rustydrive-mobile/
- Privacy Policy: https://cvbutani.github.io/rustydrive-mobile/privacy/
- Support: https://cvbutani.github.io/rustydrive-mobile/support/

To publish: merge the `docs/` folder to `main`, then open **Settings → Pages → Build and deployment → Deploy from a branch**, choose `main` and `/docs`, and save. `docs/.nojekyll` disables Jekyll processing. The pages are self-contained (local fonts, local SVG logo and favicon, strict Content-Security-Policy, no third-party requests or analytics). Preview locally with:

```bash
python -m http.server 8099 --directory docs
```

## Repository layout

```
rustydrive-mobile/
├── settings.gradle.kts, build.gradle.kts, gradle.properties
├── gradle/libs.versions.toml              # pinned versions
├── shared/                               # KMP module: Android + 3 iOS targets
│   └── src/
│       ├── commonMain/kotlin/com/sonicstarsolutions/rustyfiles/shared/
│       │   ├── AppContainer.kt            # manual DI composition root
│       │   ├── auth/                      # Session, TokenStore, AuthRepository (+ validator)
│       │   ├── core/                      # AppResult/AppError, DispatcherProvider
│       │   ├── data/                      # FileRepository, LibraryRepository, FileCache, UploadQueue
│       │   ├── db/                        # SQLDelight cache + upload queue implementations
│       │   ├── domain/FileKinds.kt
│       │   ├── network/                   # Ktor client factory, ApiClient, DTOs
│       │   ├── presentation/              # browse, login, library state holders
│       │   ├── sync/SyncEngine.kt         # delta sync + full resync
│       │   └── transfers/UploadManager.kt # persisted resumable TUS queue
│       ├── commonMain/sqldelight/         # file_node, sync_state, upload_task schemas
│       ├── commonTest/                    # unit tests (fakes, MockEngine)
│       ├── androidHostTest/               # SQLDelight cache test on the JDBC driver
│       ├── androidMain/                   # Keystore token store, Android drivers
│       └── iosMain/                       # NSUserDefaults settings, native SQLite driver
├── androidApp/                           # Compose UI: login, browse, viewer, library, uploads
├── iosApp/                               # SwiftUI app (hand-written Xcode project)
└── openapi/openapi.json                  # RustyDrive API contract snapshot
```

## Prerequisites

| Tool | Requirement |
| --- | --- |
| JDK | 17+ (21 recommended); set `JAVA_HOME` |
| Android SDK | Platform 37.1 (`compileSdk = 37` + `compileSdkMinor = 1`), Build-Tools, platform-tools |
| macOS + Xcode | 16+ for iOS only |

Android SDK location comes from `ANDROID_HOME` or an untracked `local.properties`:

```properties
sdk.dir=C:/Users/you/AppData/Local/Android/Sdk
```

## Build and test

```bash
# Shared tests (commonTest runs on the Android host target)
./gradlew :shared:testAndroidHostTest

# Android APK
./gradlew :androidApp:assembleDebug

# Install on a running emulator/device
./gradlew :androidApp:installDebug

# macOS only
./gradlew :shared:iosSimulatorArm64Test
open iosApp/iosApp.xcodeproj
```

On Windows use `.\gradlew.bat`.

## Versioning and CI/CD

Both apps read their version from `version.properties` at the repository root:

```properties
VERSION_NAME=0.1.0
VERSION_CODE=1
```

Android reads it in `androidApp/build.gradle.kts`; iOS includes it from
`iosApp/Configuration/Config.xcconfig` (`MARKETING_VERSION` / `CURRENT_PROJECT_VERSION`). Builds
never bump the version.

### Workflows (`.github/workflows/`)

| Workflow | Trigger | What it does |
| --- | --- | --- |
| `ci.yml` | Every pull request and push to `main` | Android: `:shared:testAndroidHostTest` + `:androidApp:assembleDebug`. iOS: `:shared:iosSimulatorArm64Test` + simulator `xcodebuild` (no signing). |
| `bump.yml` | Manual (`workflow_dispatch`) | Bumps `version.properties`, commits to `main`, creates tag `v{VERSION_NAME}-{VERSION_CODE}`, pushes commit + tag, then calls `release.yml` in the same run. Inputs: `bump` (`build` default, `patch`, `minor`, `major`), `upload_targets`, `play_track`. |
| `release.yml` | `workflow_call` (from `bump.yml`), `workflow_dispatch`, or push of a `v*` tag | Verifies the tag is on `main` and matches `version.properties`, builds signed Android AAB/APK and iOS IPA, archives artifacts, and uploads to Google Play / TestFlight when selected. Tag pushes upload to both Play `internal` and TestFlight. |

Bumping works like this (`VERSION_CODE` always increments by one):

| `bump` | `VERSION_NAME` | Tag |
| --- | --- | --- |
| `build` (default) | unchanged | `v0.1.0-2` |
| `patch` | `0.1.0` → `0.1.1` | `v0.1.1-2` |
| `minor` | `0.1.0` → `0.2.0` | `v0.2.0-2` |
| `major` | `0.1.0` → `1.0.0` | `v1.0.0-2` |

### Repository configuration

Variables (`Settings → Secrets and variables → Actions → Variables`):

| Name | Purpose |
| --- | --- |
| `ANDROID_KEY_ALIAS` | Android release key alias |
| `APPLE_TEAM_ID` | Apple Developer Team ID |
| `IOS_BUNDLE_ID` | iOS bundle identifier |
| `APPLE_API_KEY_ID` | App Store Connect API key ID |
| `APPLE_API_ISSUER_ID` | App Store Connect API issuer ID |

Secrets — files/keys/JSON are base64 strings, passwords are plain text:

| Name | Encoding | Purpose |
| --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | base64 | Android release keystore (`.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` | plain | Keystore password |
| `ANDROID_KEY_PASSWORD` | plain | Key password |
| `PLAY_STORE_SERVICE_ACCOUNT_JSON_BASE64` | base64 | Google Play service account JSON |
| `APPLE_CERTIFICATE_P12_BASE64` | base64 | Apple Distribution certificate (`.p12`) |
| `APPLE_CERTIFICATE_P12_PASSWORD` | plain | Certificate password |
| `IOS_PROVISIONING_PROFILE_BASE64` | base64 | App Store provisioning profile |
| `APPLE_API_KEY_P8_BASE64` | base64 | App Store Connect API key (`.p8`) |

Release uploads are only wired once the stores are set up: the Play Console app must exist (with an
initial AAB uploaded manually), and App Store Connect needs an app record for the bundle ID.

## How it works

- **Auth:** paste an `rf_` personal API token (created in the RustyDrive web UI, Settings) and a
  server URL. The token is validated with `GET /api/fs` before being persisted. Android keeps it
  AES-GCM encrypted under an Android Keystore key; iOS keeps it in the Keychain.
- **Sync:** the SQLDelight cache is kept current by replaying `/api/changes` from a persisted cursor;
  `reset: true` triggers a full paginated tree walk. Android runs it through WorkManager
  (15-minute periodic + on-demand); iOS through `BGTaskScheduler` (`com.sonicstarsolutions.rustyfiles.app.refresh`).
- **Uploads:** TUS 1.0.0 chunks (8 MiB, sha256 checksum) from a persisted queue; the server offset is
  re-queried before resuming, so process death or a dropped network never corrupts an upload.
- **Downloads/editing:** streamed to disk with Ktor; text saves send `If-Match` with the ETag so a
  concurrent edit from another device fails with 412 instead of being overwritten.
- **Native UI, shared state:** state holders expose `StateFlow`; Compose collects them directly,
  SwiftUI consumes them through SKIE as `AsyncSequence`.

## Known limitations

- iOS cannot be built or run on the Windows development machine; it relies on CI.
- iOS uploads continue in-process / via `BGProcessingTask`; a true background `URLSession` chunk
  uploader is a follow-up. TUS resume makes interrupted uploads safe.
- Android uploads run in a foreground WorkManager worker; large uploads resume in later runs.
- No biometric app lock or localization yet.
- The web-facing RustyDrive server must be reachable over TLS in production; cleartext HTTP is only
  for local development (see the network security config).

### Emulator networking

The emulator normally reaches a server on the host through `http://10.0.2.2:8080`. On some Windows
setups that TCP path times out for the app while still working from the emulator shell. Reliable
fallback:

```bash
adb reverse tcp:8080 tcp:8080
# then use http://localhost:8080 in the app's Server URL field
```

`adb reverse` must be re-run after the adb server restarts or the device reconnects. For a physical
device, use the host's LAN IP and add that exact IP to
`androidApp/src/main/res/xml/network_security_config.xml` for cleartext HTTP, or serve RustyDrive
over HTTPS.

## Pinned versions

Kotlin `2.4.21` (SKIE 0.10.16 compatibility), AGP `9.5.3`, Gradle `9.6.1`, SKIE `0.10.16`, Ktor
`3.6.2`, coroutines `1.11.0`, serialization `1.13.0`, SQLDelight `2.4.1`, Okio `3.18.2`, Compose BOM
`2026.12.00`, min SDK 26 / compile SDK 37.1.

## License

[MIT](LICENSE). Bundled fonts (Barlow, Barlow Condensed, DM Mono) are under the SIL Open Font License,
and the Material Symbols icons are under Apache 2.0; their licence texts ship alongside the files.
