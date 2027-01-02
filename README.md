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

## Privacy, support and store pages

The public RustyDrive pages are static HTML in `docs/` and are published with GitHub Pages (project site):

- Home: https://cvbutani.github.io/rustydrive-mobile/
- Privacy Policy: https://cvbutani.github.io/rustydrive-mobile/privacy/
- Support: https://cvbutani.github.io/rustydrive-mobile/support/

To publish: merge the `docs/` folder to `main`, then open **Settings → Pages → Build and deployment → Deploy from a branch**, choose `main` and `/docs`, and save. `docs/.nojekyll` disables Jekyll processing. The pages are self-contained (local fonts, local SVG logo and favicon, strict Content-Security-Policy, no third-party requests or analytics). Preview locally with:

```bash
python -m http.server 8099 --directory docs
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

CI/CD, versioning, release workflows and repository secrets are documented in
[WORKFLOWS.md](WORKFLOWS.md).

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

## Pinned versions

Kotlin `2.4.21` (SKIE 0.10.16 compatibility), AGP `9.5.3`, Gradle `9.6.1`, SKIE `0.10.16`, Ktor
`3.6.2`, coroutines `1.11.0`, serialization `1.13.0`, SQLDelight `2.4.1`, Okio `3.18.2`, Compose BOM
`2026.12.00`, min SDK 26 / compile SDK 37.1.

## License

[MIT](LICENSE). Bundled fonts (Barlow, Barlow Condensed, DM Mono) are under the SIL Open Font License,
and the Material Symbols icons are under Apache 2.0; their licence texts ship alongside the files.
