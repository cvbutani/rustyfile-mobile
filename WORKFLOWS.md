# Workflows, versioning and releases

CI/CD reference for RustyDrive Mobile. Build and test commands live in the
[README](README.md#build-and-test).

## Versioning

Both apps read their version from `version.properties` at the repository root:

```properties
VERSION_NAME=0.1.0
VERSION_CODE=1
```

Android reads it in `androidApp/build.gradle.kts`; iOS includes it from
`iosApp/Configuration/Config.xcconfig` (`MARKETING_VERSION` / `CURRENT_PROJECT_VERSION`). Builds
never bump the version.

## Workflows (`.github/workflows/`)

| Workflow | Trigger | What it does |
| --- | --- | --- |
| `ci.yml` | Every pull request and push to `main` | Android: `:shared:testAndroidHostTest` + `:androidApp:assembleDebug`. iOS: `:shared:iosSimulatorArm64Test` + simulator `xcodebuild` (no signing). |
| `bump.yml` | Manual (`workflow_dispatch`) | Bumps `version.properties`, commits to `main`, creates tag `v{VERSION_NAME}-{VERSION_CODE}`, pushes commit + tag, then calls `release.yml` in the same run. Inputs: `bump` (`build` default, `patch`, `minor`, `major`), `upload_targets`, `play_track`. |
| `release.yml` | `workflow_call` (from `bump.yml`), `workflow_dispatch`, or push of a `v*` tag | Verifies the tag is on `main` and matches `version.properties`, builds signed Android AAB/APK and iOS IPA, archives artifacts, and uploads to Google Play / TestFlight when selected. Tag pushes upload to both Play `internal` and TestFlight. |

Release runs upload these artifacts: `rustydrive-android-aab`, `rustydrive-android-apk` and
`rustydrive-ios-ipa`. Download them from the run's summary page in the **Actions** tab (GitHub
sign-in required).

## Bumping

`bump.yml` works like this (`VERSION_CODE` always increments by one):

| `bump` | `VERSION_NAME` | Tag |
| --- | --- | --- |
| `build` (default) | unchanged | `v0.1.0-2` |
| `patch` | `0.1.0` → `0.1.1` | `v0.1.1-2` |
| `minor` | `0.1.0` → `0.2.0` | `v0.2.0-2` |
| `major` | `0.1.0` → `1.0.0` | `v1.0.0-2` |

## Repository configuration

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
