# iOS UI sweep — findings and bug TODO

Date: 2026-12-15
Build: Debug, `iosApp` scheme, app `app.rustyfile.ios`
Devices: iPhone 17 Pro (iOS 26.0, simulator), iPad Pro 13-inch M5 (iOS 26.3, simulator)
Method: XCUITest harness driving the real app against a local mock of the RustyFile HTTP API
(`rf_uitest` token, seeded listings, trash, favourites, versions and archive endpoints).

Everything below was reproduced by tapping through the UI, not by reading code.

## Fixed during this sweep

- [x] **iPad login: the connect form collapsed into the left column**
      The regular-width layout put `connectForm` directly in the two-column `HStack`, so it
      hugged the hero text. Wrapped it in a `VStack` in `formPanel`; the form now sits in its
      own right-hand panel.
      Files: `iosApp/iosApp/ContentView.swift`

- [x] **Search: clearing the field restarted the previous search**
      Tapping the ✕ in the search field cleared the query and then resigned focus. UIKit pushed
      the stale text back through the binding on resign, so the field refilled with the old
      query and the debounced search ran again ("Searching for “welcome”…"), leaving the user
      stuck in search results instead of the folder listing.
      Fix: the clear action no longer resigns focus (`viewModel.clearSearch()` only).
      Repro (before fix): Files → type `welcome` → tap ✕ → field still says `welcome` and the
      spinner/result list returns.
      Files: `iosApp/iosApp/FilesView.swift`

- [x] **“Move to Trash” and “Delete forever” never asked for confirmation**
      Three `.alert` modifiers were stacked on the same view (`namePrompt`, `deletePrompt`,
      `libraryPrompt`). SwiftUI honours one alert modifier per view, so only the first (rename /
      new-folder) ever presented; confirming a delete or a permanent purge did nothing.
      Fix: the delete prompt now lives on the Files tab and the library prompt on the Library
      tab, each on its own view.
      Repro (before fix): file actions → Move to Trash → no alert, nothing deleted.
      Files: `iosApp/iosApp/ContentView.swift`

- [x] **Build blockers** (needed before any UI testing)
      Okio `.use` on Kotlin/Native (`ApiClient`, `UploadManager`), Swift `UserDefaultsSettingsStore(defaults:)`
      call, main-actor `activePlayer` access from `deinit`, and `-lsqlite3` in `OTHER_LDFLAGS`.

- [x] **The API token field triggered the iOS “Save Password?” prompt**
      Typing the `rf_…` token into the secure field and connecting made iOS offer to save it to
      Passwords like a website login. The token is already kept in the Keychain, so the field is
      now marked `.textContentType(.oneTimeCode)` to suppress AutoFill; verified that no prompt
      appears after connecting.
      Files: `iosApp/iosApp/ContentView.swift` (token field in `LoginView`)

- [x] **Breadcrumb buttons exposed an uppercased VoiceOver label**
      `.textCase(.uppercase)` on the crumb text also transformed the button's explicit
      `.accessibilityLabel`, so VoiceOver announced `BREADCRUMB ROOT` instead of
      “Breadcrumb Root”. The crumb string is now uppercased before it reaches `Text`, leaving
      the accessibility label in normal case.
      Files: `iosApp/iosApp/FilesView.swift` (breadcrumbRail)

- [x] **Action sheet header repeated the file name at the root level**
      The header showed name + path + meta; at the root `path == name`, so VoiceOver read
      “welcome.txt, welcome.txt, …”. The path line is now hidden when it matches the name.
      Files: `iosApp/iosApp/FilesView.swift` (`FileActionSheet.header`)

- [x] **Files overflow menu opened in the wrong place**
      The “3 dots” button used a SwiftUI `.confirmationDialog`, which on iOS 26 presented as a
      large floating popover centred over the toolbar/tab bar on both iPad and iPhone. Replaced
      it with the design's own menu surfaces: iPad gets a 214pt top-right surface card anchored
      under the toolbar (Refresh folder, divider, Disconnect server); iPhone presents the menu
      in the same native `.sheet` (fixed detent + drag indicator) as the row action sheet, with
      its own content (New folder, Refresh folder, Disconnect server, Cancel). Both dismiss on
      scrim tap.
      Files: `iosApp/iosApp/ContentView.swift`, `iosApp/iosApp/FilesView.swift`
      (`FilesOverflowMenu`)

- [x] **Library stats strip stretched to half the screen**
      `FoundryStatsStrip` placed flexible `.frame(maxHeight: .infinity)` dividers as siblings of
      the cells inside a `VStack`, so the strip expanded vertically and pushed the list down.
      The dividers are now trailing overlays on each cell, giving the strip its natural ~50pt
      height. The Transfers summary strip had the same layout and was fixed the same way.
      Files: `iosApp/iosApp/FoundryComponents.swift`

- [x] **Media player had no bottom info / transport bar**
      Video only showed the bare AVPlayer stage with no filename, quality, time or controls.
      Added the design's dark glass control card (`MediaControlsBar`) with filename, `HLS · 300p`
      (resolution read from the video track, bitrate for audio), elapsed/total time, scrubbable
      track, ±10s buttons and orange play/pause button, plus the design's audio plate and a
      centre play overlay when paused. Fixed playback-state attachment (`@Published` notifies in
      `willSet`, so the emitted `AVPlayer` is now passed directly instead of re-reading the
      stale property). Files: `iosApp/iosApp/ViewerViews.swift`

- [x] **iPhone screens had a tall empty band above the title**
      Native large-title navigation bars reserve an empty 44pt toolbar row above the title,
      pushing Files / Library / Transfers down and leaving a large gap on iPhone. Added
      `foundryScreenTitle()` (`.toolbarTitleDisplayMode(.inlineLarge)` on compact, regular large
      title unchanged on iPad) so the large Barlow title sits on the leading edge of the same
      toolbar row as the Files tools, matching the design header.
      Files: `iosApp/iosApp/Theme.swift`, `FilesView.swift`, `LibraryView.swift`, `TransfersView.swift`

- [x] **Empty-state “Browse files” could reopen a stale Files screen**
      “Browse files” on Transfers (and Library empty states) only changed the selected tab, so a
      previous search query or open folder could still be showing. It now clears the search and
      opens the root listing before switching to the Files tab.
      Files: `iosApp/iosApp/BrowseViewModel.swift` (`browseFilesFromEmptyState()`),
      `TransfersView.swift`, `LibraryView.swift`

## Open

None from this sweep. The items under “Not covered” below still need their own pass.

## Verified working (both devices)

All 10 UI flows below pass on iPhone 17 Pro (iOS 26.0) and iPad Pro 13-inch M5 (iOS 26.3):

| Flow | What was tapped / checked |
| --- | --- |
| Login | help sheet open/close, token show/hide, Connect, error-free root listing |
| Browse | root sections, folder push, breadcrumb back, search + clear |
| Folder CRUD | New folder (Create disabled while empty), rename, Move to Trash with confirm |
| Editor | row tap opens editor, type, Save → Saved state, back to Files |
| Image preview | actions → Preview image, image renders, Back to files |
| Library | Favourites / Recent / Trash / Versions sections |
| Favourites | add from action sheet, appears in Library, remove + snackbar |
| Downloads | file download and folder ZIP download snackbars |
| Version history | actions → Version history opens Library → Versions prefilled, empty state |
| Trash | restore from Trash, delete again, Delete forever confirm + purge |
| Transfers | empty state, Upload presents the system document picker |
| Session | overflow menu → Disconnect → back to Connect screen |

## Observed, not an app defect

- The system document picker (Upload) presents a blank sheet for ~15–20 s on a cold simulator
  boot before its “Recents / No Recents” UI appears. The app only presents `.fileImporter`;
  the delay is in the simulator's file-provider service.

## Not covered by this sweep

- Uploading a real file end to end (queue, progress, cancel, retry) — the simulator has no
  local documents to pick, so only the picker presentation was verified.
- Audio playback over a real signed media URL (video playback, controls, scrubbing and the
  bottom info bar were verified against a local test clip in the mock).
- Error and edge states against a failing/locked server: 401 after token revocation, offline
  refresh, conflict-on-save, pagination (`next_cursor`).
- Background sync (`BGAppRefreshTask`) and push-style change polling.
- Dynamic Type / VoiceOver passes beyond the labels noted above.

## Re-running the sweep

The harness is intentionally outside the repo (no UI-test target in `iosApp.xcodeproj`):

- Tests: `/private/var/folders/rr/1d4dng7121v644p0njmfcwjw0000gn/T/opencode/uitest/Tests/RustyFileUITests.swift`
- Mock API: `/private/var/folders/rr/1d4dng7121v644p0njmfcwjw0000gn/T/opencode/rustyfile-mock.py`
  (`python3 rustyfile-mock.py`, listens on `http://localhost:8080`, token `rf_uitest`)

Run with (simulator must have the app installed and its keychain reset for `test01`):

```sh
cd .../uitest
xcodebuild test -project RustyFileUITests.xcodeproj -scheme RustyFileUITests \
  -destination 'platform=iOS Simulator,id=D9009E89-D028-4E94-A1DD-3D4503CE1E6E' \
  -only-testing:RustyFileUITests/RustyFileUITests
```
