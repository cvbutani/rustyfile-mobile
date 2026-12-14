# RustyFile Mobile

Kotlin Multiplatform mobile client for the RustyFile backend: **shared Kotlin logic** (networking,
auth, sync, transfers, storage, state holders) with **native UI** — Jetpack Compose on Android and
SwiftUI on iOS. This repository is a separate project from the RustyFile backend repo.

> **Status: Phase 0 (scaffold).** The project structure, Gradle build, shared smoke state holder +
> test, Android Compose shell and Xcode shell are in place. Auth, DTOs, SQLDelight schema, sync and
> transfers are intentionally left as clearly marked `TODO`s for later phases (see the table at the
> bottom). The scaffold was authored on a machine without JDK/Gradle/Android SDK/Xcode, so it has
> **not been compiled yet** — the commands below are the first thing to run on a real dev machine.

## Repository layout

```
rustyfile-mobile/
├── settings.gradle.kts            # :shared + :androidApp
├── build.gradle.kts               # plugin aliases (apply false)
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml         # pinned versions (see table below)
│   └── wrapper/gradle-wrapper.properties   # wrapper jar/scripts are NOT committed
├── shared/                        # KMP module: android + iosArm64 + iosSimulatorArm64 + iosX64
│   ├── build.gradle.kts           # Ktor, SQLDelight, SKIE, Android-KMP library plugin
│   └── src/
│       ├── commonMain/kotlin/app/rustyfile/shared/
│       │   ├── AppContainer.kt
│       │   ├── core/{Result.kt, DispatcherProvider.kt}
│       │   ├── auth/{Session.kt, TokenStore.kt, AuthRepository.kt}
│       │   ├── network/HttpClientFactory.kt
│       │   ├── db/DatabaseDriverFactory.kt
│       │   └── presentation/BrowseStateHolder.kt
│       ├── commonTest/kotlin/app/rustyfile/shared/presentation/BrowseStateHolderTest.kt
│       ├── androidMain/kotlin/app/rustyfile/shared/
│       │   ├── auth/AndroidTokenStore.kt       # Keystore-backed stub (TODO Phase 1)
│       │   └── db/DatabaseDriverFactory.android.kt
│       └── iosMain/kotlin/app/rustyfile/shared/
│           ├── auth/KeychainTokenStore.kt      # Keychain stub (TODO Phase 1)
│           └── db/DatabaseDriverFactory.ios.kt
├── androidApp/                    # single-activity Compose (Material 3) shell
│   ├── build.gradle.kts
│   └── src/main/{AndroidManifest.xml, kotlin/app/rustyfile/android/..., res/...}
├── iosApp/                        # hand-written Xcode project + SwiftUI shell
│   ├── README.md                  # how the Xcode build phase + SKIE integration work
│   ├── Configuration/Config.xcconfig
│   ├── iosApp/{iOSApp.swift, ContentView.swift, BrowseViewModel.swift, Info.plist, Assets.xcassets}
│   └── iosApp.xcodeproj/...
└── openapi/
    ├── openapi.json               # snapshot of RustyFile/tests/fixtures/openapi.json
    └── README.md                  # regenerating DTOs/client with openapi-generator
```

## Prerequisites

| Tool | Requirement | Notes |
| --- | --- | --- |
| JDK | **17 or newer** (21 recommended) | Required by AGP 9.5 / Gradle 9.6. Set `JAVA_HOME`. |
| Android SDK | **Platform 37** (Android 17) + Build-Tools + platform-tools | Compose BOM 2026.12.00 / AndroidX 2026.11+ require `compileSdk = 37`. Install via Android Studio SDK Manager. |
| Android Studio | Latest stable that supports AGP 9.5 | For running/editing `androidApp`. |
| Gradle | 8.5+ **once**, only to generate the wrapper | The build itself uses Gradle 9.6.1 via the wrapper. |
| macOS + Xcode | **Xcode 16+** on macOS only | Needed to compile Kotlin/Native iOS targets and build `iosApp`. Linux/Windows cannot build iOS targets. |
| Node.js | 18+ (optional) | Only for `npx @openapitools/openapi-generator-cli` in Phase 1. |

## First-time setup

The Gradle wrapper **JAR is binary and is not committed**, so generate the wrapper once on a machine
with Gradle installed (this also creates `gradlew` and `gradlew.bat`):

```bash
# from the repo root — keeps the pinned Gradle 9.6.1 distribution
gradle wrapper --gradle-version 9.6.1 --distribution-type bin
```

Then point Gradle at your Android SDK, either with `ANDROID_HOME` or with an untracked
`local.properties` in the repo root:

```properties
# local.properties (git-ignored)
sdk.dir=/Users/you/Library/Android/sdk
# Windows: sdk.dir=C:/Users/you/AppData/Local/Android/Sdk
```

On Windows use `.\gradlew.bat` instead of `./gradlew`.

## Next commands

```bash
# 1. Shared smoke test on the Android/JVM host target (runs commonTest)
./gradlew :shared:testAndroidHostTest

# 2. Android debug APK
./gradlew :androidApp:assembleDebug
#    ...or install on a running emulator/device:
./gradlew :androidApp:installDebug

# 3. Full build (on Linux/Windows, iOS compile tasks are skipped automatically)
./gradlew build

# 4. macOS only: shared tests on the iOS simulator (Apple Silicon; use iosX64Test on Intel)
./gradlew :shared:iosSimulatorArm64Test

# 5. macOS only: build/run the iOS app
open iosApp/iosApp.xcodeproj      # pick the iosApp scheme + an iPhone simulator, press Run
# or from the CLI (pick an available simulator from `xcrun simctl list devices available`):
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 16' build
```

Notes:

- Use explicit task names (`:shared:testAndroidHostTest`, `:shared:allTests`, `:shared:iosSimulatorArm64Test`).
  With the AGP 9 Android-KMP library plugin, plain `test` does not reliably cover all host tests.
- `./gradlew :shared:allTests` runs every test task available on the host (Android host test +
  iOS simulator tests on macOS).
- Run the Android app: open the repo root in Android Studio, select the `androidApp` configuration
  and an emulator, then Run. The Phase 0 screen shows the shared `StateFlow<String>` message.
- Run the iOS app: see `iosApp/README.md`. For a physical device, set `TEAM_ID` in
  `iosApp/Configuration/Config.xcconfig`. No Xcode project generation tool is needed — the project
  file is checked in and its "Compile Kotlin Framework" build phase calls
  `./gradlew :shared:embedAndSignAppleFrameworkForXcode`.
- Xcode must be able to find a JDK (`JAVA_HOME`) because the build phase launches Gradle.

## Pinned versions

Versions were refreshed in December 2026 against Maven Central / Google Maven / official release
notes and pinned in `gradle/libs.versions.toml`:

| Component | Version | Why this pin |
| --- | --- | --- |
| Kotlin Multiplatform | `2.4.21` | Latest 2.4.x patch. **Not 2.5.0**: SKIE 0.10.16 (latest) supports Kotlin only up to 2.4.21. |
| Android Gradle Plugin | `9.5.3` | Latest stable AGP 9.5 patch. |
| Gradle | `9.6.1` | AGP 9.5 requires Gradle ≥ 9.6.0; 9.6.1 is the matching patch release. |
| SKIE | `0.10.16` | Latest release; adds Kotlin 2.4.21 support. |
| Ktor client | `3.6.2` | Latest 3.6.x patch (OkHttp on Android, Darwin on iOS). |
| kotlinx.coroutines | `1.11.0` | Latest stable. |
| kotlinx.serialization | `1.13.0` | Latest stable. |
| SQLDelight | `2.4.1` | Latest stable (AGP 9 DSL compatible). |
| Compose BOM | `2026.12.00` | Latest stable BOM (Compose UI 1.13.1, Material3 1.5.0). |
| AndroidX Activity / Lifecycle / WorkManager / Core | `1.13.0` / `2.11.1` / `2.12.0` / `1.19.1` | Latest stable releases. |
| Android compile/target SDK | `37` / `37` | Required by Compose UI 1.13.x / Material3 1.5.0 / Lifecycle 2.11.1 (`minCompileSdk=37`). |
| Android min SDK | `26` | Android 8.0+. |

## Architecture decisions carried into the scaffold

These are the locked decisions from the architecture plan; Phase 0 only lays the rails for them.

- **Native UI, shared state.** Shared `StateHolder`s own state and expose `StateFlow`; Android wraps
  them in a `ViewModel` (`BrowseViewModel`) and collects with `collectAsStateWithLifecycle`; iOS
  wraps them in an `ObservableObject` (`BrowseViewModel.swift`) and consumes the flow via **SKIE** as
  a Swift `AsyncSequence` (`for await message in stateHolder.state`).
- **SKIE for Flow bridging.** `co.touchlab.skie` is applied in `shared`; the framework `Shared` is
  built with SKIE transformations. Analytics upload is disabled.
- **DTOs generated from OpenAPI.** `openapi/openapi.json` is a copy of the RustyFile fixture; the
  `kotlin` + `multiplatform` openapi-generator command is documented in `openapi/README.md`.
  Generated client code will sit behind the shared `HttpClientFactory` / `ApiClient` in Phase 1.
- **Short-lived signed media URLs.** iOS media playback will use backend-issued, short-lived,
  path-scoped signed URLs so `AVPlayer` can stream natively without custom headers (Phase 2).
- **Background transfers from the start.** WorkManager is already on the Android app classpath
  (wiring in Phase 3 sync / Phase 4 foreground-service transfers); iOS will use a background
  `URLSession` for chunk uploads plus `BGTaskScheduler` (Phase 3/4).
- **Secure token storage.** Android → Keystore-encrypted storage; iOS → Keychain
  (`kSecClassGenericPassword`, `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`). Both are
  `TODO(Phase 1)` stubs today; the app shell never calls them.
- **Auth placeholder.** `HttpClientFactory` installs Ktor `Auth { bearer { loadTokens { … } } }`
  against `AuthRepository.currentToken()`, with `Authorization` redacted from logs. Token
  validation via `GET /api/fs` is `TODO(Phase 1)`.

### AGP 9 note (why `shared` has `android { }` instead of `androidTarget()`)

AGP 9 no longer allows `com.android.library`/`com.android.application` in the same Gradle module as
`org.jetbrains.kotlin.multiplatform`, so `androidTarget()` is gone for new projects. The official
replacement is the Android-KMP library plugin (`com.android.kotlin.multiplatform.library`), which
declares the Android target as `kotlin { android { … } }` inside the KMP block — that is what
`shared/build.gradle.kts` uses, with `withHostTest {}` so `commonTest` runs as
`:shared:testAndroidHostTest`. Correspondingly, `androidApp` applies `com.android.application` +
`org.jetbrains.kotlin.plugin.compose` and relies on AGP 9's built-in Kotlin (no
`org.jetbrains.kotlin.android` plugin).

## What is deliberately left as TODO

| Where | TODO | Phase |
| --- | --- | --- |
| `shared/src/androidMain/.../AndroidTokenStore.kt` | Keystore-backed encrypt/decrypt/persist | 1 |
| `shared/src/iosMain/.../KeychainTokenStore.kt` | Keychain `SecItem*` implementation | 1 |
| `StoredAuthRepository.saveSession` | Validate token with `GET /api/fs`, persist server URL, error mapping | 1 |
| `shared/src/commonMain/sqldelight/...` | `.sq` tables/queries from the plan; wire `AndroidSqliteDriver` / `NativeSqliteDriver` | 3 |
| `androidApp` | WorkManager workers (periodic 15-min sync), foreground service for transfers | 3 / 4 |
| `iosApp` | `BGTaskScheduler`, background `URLSession`, document picker, Keychain use | 1 / 3 / 4 |
| `openapi/` | Generate client + contract test | 1 |

## What must be verified on a real dev machine

This scaffold was produced without a JDK, Gradle, Android SDK, or Xcode, so nothing has been
compiled or executed. On a real machine:

1. `gradle wrapper --gradle-version 9.6.1` succeeds and creates `gradlew`, `gradlew.bat`,
   `gradle/wrapper/gradle-wrapper.jar`.
2. `./gradlew :shared:testAndroidHostTest` passes `BrowseStateHolderTest`.
3. `./gradlew :androidApp:assembleDebug` produces a debug APK; installing it shows the placeholder
   Browse screen with the shared-state message.
4. On macOS: `./gradlew :shared:iosSimulatorArm64Test` passes, and `iosApp` builds/runs in Xcode
   (framework linked with SKIE, `for await` updates the SwiftUI screen).
5. If any version pin in `gradle/libs.versions.toml` disagrees with the toolchain in use (AGP/Kotlin
   compatibility moves quickly), adjust only the version catalog.
