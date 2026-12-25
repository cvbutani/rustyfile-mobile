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
   (`TEAM_ID=...`). The bundle id defaults to `com.sonicstarsolutions.rustyfiles.app` and the product name to
   `RustyDrive`.

`Info.plist` keeps `NSAppTransportSecurity → NSAllowsLocalNetworking = true` so plain-HTTP dev
servers on `localhost`/the LAN work; production servers should use HTTPS.

## Files

| Path | Purpose |
| --- | --- |
| `iosApp.xcodeproj/project.pbxproj` | Hand-written Xcode project (objectVersion 56, compatible with Xcode 14+); includes the Foundry sources and bundled fonts. |
| `iosApp.xcodeproj/xcshareddata/xcschemes/iosApp.xcscheme` | Shared scheme so `xcodebuild -scheme iosApp` works without opening Xcode first. |
| `iosApp/Configuration/Config.xcconfig` | `TEAM_ID`, `BUNDLE_ID`, `APP_NAME`. |
| `iosApp/iosApp/iOSApp.swift` | SwiftUI `@main` entry point; configures the large-title face and starts the view model. |
| `iosApp/iosApp/BrowseViewModel.swift` | `ObservableObject` wrapper around the shared state holders/upload manager (SKIE flow bridging) plus UI-only state (tab, editor dirty/conflict, prompt validation, versions prefill). |
| `iosApp/iosApp/Theme.swift` | Foundry semantic colour tokens, typography helpers (Barlow Condensed / DM Mono with system fallback), metrics, formatting and highlighting helpers. |
| `iosApp/iosApp/FoundryComponents.swift` | Shared Foundry components: emblem, type tiles, ledger rows, Pour Line, upload ticker, stats/summary strips, banners, empty states, buttons, action rows, snackbar, dark media glass. |
| `iosApp/iosApp/ContentView.swift` | Auth gate, Connect screen + token help sheet, and the authenticated `TabView` shell (Files / Library / Transfers) with root sheets and alerts. |
| `iosApp/iosApp/FilesView.swift` | Files tab: toolbar, breadcrumbs, solid search, ticker, phone ledger and iPad two-pane ledger, search results, pagination, states, and the file action sheet/popover. |
| `iosApp/iosApp/LibraryView.swift` | Library tab: segmented picker, stats strip, Favourites / Recent / Trash / Versions with restore, delete-forever and version-restore alerts. |
| `iosApp/iosApp/SettingsView.swift` | Settings pushed from the Files toolbar gear with the same chevron back header as Files: server URL + copy + disconnect confirm, appearance override (System / Light / Dark), cache size + clear cache confirm, app version. |
| `iosApp/iosApp/TransfersView.swift` | Transfers tab: summary strip, Uploading / Needs attention / Finished sections, Pour Line rows, Retry/Remove/Dismiss, empty queue. |
| `iosApp/iosApp/ViewerViews.swift` | Editor (DM Mono code surface + line-number gutter, conflict banner, discard guard, status strip), dark matte Image viewer, `AVPlayerViewController` Media player. |
| `iosApp/iosApp/Fonts/` | Bundled Barlow Condensed (600/700) and DM Mono (400/500) OFL TTFs with licence files; registered via `UIAppFonts` in `Info.plist`. |
| `iosApp/iosApp/Info.plist` | Bundle metadata, orientations, background modes (fetch/processing/audio), local-networking ATS exception, `UIAppFonts`. |
| `iosApp/iosApp/Assets.xcassets` | Foundry semantic colour sets (Any/Dark), `AccentColor` (rust light/dark); `AppIcon` slot is still empty. |

## Foundry UI shell (authored, not yet compiled on macOS)

- iOS 16.0 minimum, `TARGETED_DEVICE_FAMILY = "1,2"`. System chrome only: `TabView` + `NavigationStack`s, `.tabViewStyle(.sidebarAdaptable)` (iOS 18+), `.tabBarMinimizeBehavior(.onScrollDown)` and `.glassEffect` for media overlay controls (iOS 26+). No custom bar backgrounds.
- Content (ledger rows, type tiles, search field, editor, stats strip, Pour Line) stays solid Foundry. Touch targets are ≥ 44 pt; Reduce Motion, Reduce Transparency and Increase Contrast are honoured in Foundry-authored motion/materials.
- First macOS pass (Xcode 27) must build, run on iPhone/iPad simulators in both orientations and Split View widths, and confirm the iOS 18/26-gated API names plus the editor gutter alignment and AVPlayerViewController behaviour.

## What is not here yet

- App icon artwork (the `AppIcon` set has only the empty 1024×1024 slot; layered Icon Composer treatment is a follow-up).
- True background `URLSession` chunk uploader (uploads currently continue in-process / `BGProcessingTask`).
- Unit/UI test targets; shared tests run from Gradle via `:shared:iosSimulatorArm64Test`.
