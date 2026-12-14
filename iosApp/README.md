# iosApp (SwiftUI + shared Kotlin framework)

Hand-written Xcode project (no XcodeGen/Tuist) that consumes the `:shared` Kotlin Multiplatform
framework `Shared` through the Gradle task `embedAndSignAppleFrameworkForXcode`.

## How the framework gets into the app

`iosApp.xcodeproj` contains a `PBXShellScriptBuildPhase` named **Compile Kotlin Framework** that runs
before **Compile Sources**:

```sh
if [ "YES" = "$OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED" ]; then
  echo "Skipping Gradle build task invocation due to OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED environment variable set to \"YES\""
  exit 0
fi
cd "$SRCROOT/.."
./gradlew :shared:embedAndSignAppleFrameworkForXcode
```

What happens on every Xcode build:

1. Xcode exports its build settings as environment variables to the script phase
   (`CONFIGURATION`, `SDK_NAME`, `ARCHS`, `TARGET_BUILD_DIR`, `FRAMEWORKS_FOLDER_PATH`, …).
2. Gradle picks the matching Kotlin/Native target (`iosArm64` for devices, `iosSimulatorArm64` for
   Apple Silicon simulators, `iosX64` for Intel simulators), links `shared/build/.../Shared.framework`
   with SKIE applied, copies it next to the app, and code-signs it with `EXPANDED_CODE_SIGN_IDENTITY`.
3. Swift sources `import Shared`; `FRAMEWORK_SEARCH_PATHS` points at
   `$(SRCROOT)/../shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`, where the Gradle task
   stages the framework.

Because the script phase runs Gradle, **User Script Sandboxing is disabled**
(`ENABLE_USER_SCRIPT_SANDBOXING = NO`) in the project build settings, and the Xcode process needs a
working `JAVA_HOME` (Xcode inherits it from your shell/launchd environment; Android Studio's JDK or
any JDK 17+ works).

## SKIE

`shared` applies the `co.touchlab.skie` Gradle plugin, so the framework already contains SKIE's
enhancements. In `BrowseViewModel.swift` the shared `StateFlow<String>` is consumed directly as a
Swift `AsyncSequence`:

```swift
for await message in stateHolder.state { ... }
```

`AppContainer`, `KeychainTokenStore` and `DefaultDispatcherProvider.shared` are called from Swift
using SKIE's generated API (`BrowseViewModel.swift`). Analytics upload is disabled in
`shared/build.gradle.kts`.

## First run on macOS

1. Generate the Gradle wrapper once if you have not already (see the root `README.md`):
   `gradle wrapper --gradle-version 9.6.1`.
2. `open iosApp/iosApp.xcodeproj` (or build from the CLI with `xcodebuild`).
3. Choose the `iosApp` scheme and an iPhone simulator, then Run. No signing team is needed for the
   simulator.
4. For a physical device, put your Apple Developer Team ID in `Configuration/Config.xcconfig`
   (`TEAM_ID=...`). The bundle id defaults to `app.rustyfile.ios` and the product name to
   `RustyFile`.

`Info.plist` keeps `NSAppTransportSecurity → NSAllowsLocalNetworking = true` so plain-HTTP dev
servers on `localhost`/the LAN work; production servers should use HTTPS.

## Files

| Path | Purpose |
| --- | --- |
| `iosApp.xcodeproj/project.pbxproj` | Hand-written Xcode project (objectVersion 56, compatible with Xcode 14+). |
| `iosApp.xcodeproj/xcshareddata/xcschemes/iosApp.xcscheme` | Shared scheme so `xcodebuild -scheme iosApp` works without opening Xcode first. |
| `iosApp/Configuration/Config.xcconfig` | `TEAM_ID`, `BUNDLE_ID`, `APP_NAME`. |
| `iosApp/iosApp/iOSApp.swift` | SwiftUI `@main` entry point. |
| `iosApp/iosApp/BrowseViewModel.swift` | `ObservableObject` wrapper around the shared `BrowseStateHolder` (SKIE flow bridging). |
| `iosApp/iosApp/ContentView.swift` | Placeholder SwiftUI Browse screen. |
| `iosApp/iosApp/Info.plist` | Bundle metadata, orientations, local-networking ATS exception. |
| `iosApp/iosApp/Assets.xcassets` | `AccentColor`; `AppIcon` slot is empty until artwork is added. |

## What is not here yet

- App icon artwork (the `AppIcon` set has only the empty 1024×1024 slot).
- Background modes / `URLSession` background delegate (`Phase 4`), `BGTaskScheduler` identifiers
  (`Phase 3`), Keychain token implementation (`Phase 1`).
- Unit/UI test targets; shared tests run from Gradle via `:shared:iosSimulatorArm64Test`.
