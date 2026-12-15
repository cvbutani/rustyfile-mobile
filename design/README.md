# RustyFile Mobile — Foundry UI/UX Mock

An interactive, self-contained HTML prototype of the **Foundry** redesign for RustyFile Mobile. It covers the full **current** mobile feature set on **Android and iOS**, on **phone and tablet (Android tablet / iPad)**, in **light and dark**, with **iOS 26/27 Liquid Glass system chrome** preview and switchable edge states.

The design was approved and ported in two UI-only sessions: **`androidApp/**`** is implemented and verified on this machine (shared tests + debug APK + emulator smoke checks); **`iosApp/**`** is authored and statically checked but still needs a macOS/Xcode 27 build and Simulator pass. Shared/backend code was not changed.

## Open it

Open **`design/mock/index.html`** in any modern browser (double-click works; it runs from `file://` with no server or network).

- **Left rail:** Platform (Android / iOS), Appearance (Light / Dark), Device (Phone / Tablet), **iOS glass chrome** tone (Tinted / Clear — visible on iOS), and nine screens.
- **Center:** the prototype frame — phone 390 × 844 or tablet 1170 × 810 (scaled to fit) — every control inside is clickable.
- **Right panel:** purpose, Foundry moves, adaptive notes, **Tablet & iPad** notes, and **Preview state** chips for the active screen.

## What is in the prototype

| # | Screen | What to try |
|---|---|---|
| 01 | Connect | Clear a field to disable Connect; open `Settings → API Tokens`; try Connecting/Error; press Connect. Switch to Tablet for the two-column layout with a solid Foundry form panel (no glass on content). |
| 02 | Files | Open folders; search as you type; New folder (`folder-plus` in the top bar); row menus; Android Upload FAB / iOS glass toolbar `+`; states **Load more / Loading / Empty folder / Offline cached / Error**. Folder rows read `Folder · modified`; Load more is a plain footer (no remaining count); Error offers **Try again** only. On Tablet: rail (Android) or glass sidebar (iPad) + two-pane folders/files ledger. |
| 03 | Search | Results highlight name + path; **Searching / No matches**. On Tablet: two-column result grid. |
| 04 | File actions | Row kebab/ellipsis. Compare **File / Folder / Archive**: Open or Play, Download, Download ZIP (folders), Extract here (`.zip/.tar.gz/.tgz`), Rename, Favourite, Version history, separated **Move to Trash**. On Tablet the mock shows a right-edge 392px panel approximating the native iPad row-anchored glass popover. |
| 05 | Editor | Type to enable Save; Back while dirty → discard guard; **HTTP 412 conflict** → Reload. Hardware Tab inserts two spaces at the selection. |
| 06 | Image viewer | Dark matte; favourite/download; Loading/Error. iOS 26/27 shows dark glass controls and a floating glass metadata bar. |
| 07 | Media player | **Video** (HLS, simulated timeline playing/scrubbing/±10s) and **Audio** (signed URL spec plate), Loading/Error. iOS glass transport bar over dark matte. |
| 08 | Transfers | Two-cell summary (**Uploading / Needs attention**) + Pour Line rows; Retry/Remove failed upload; start an upload from Files and watch ticker/badge. When an upload reaches 100% it leaves the queue and confirms with a snackbar — no persistent Finished/Dismiss history. Empty queue state. |
| 09 | Library | Three-cell **stats strip**; Favourites, Recent, Trash (Restore; Delete forever confirm), Versions (pre-filled from a file or typed). All empty variants. |

### New since the first review

- **New folder, Rename, Move to Trash** dialogs with inline validation (blank, `/`, duplicate name), Enter-to-confirm and platform-specific dialog layout. Renaming a folder moves its children and favourites; moving to Trash updates Library stats and Restore puts the item back. Success is non-optimistic: the refreshed ledger is the confirmation, with no create/rename/delete toast (matching both native ports).
- **Download ZIP** for folders (starts/finishes with download notices) and **Extract here** for archives (the extracted folder appears in the refreshed ledger, no optimistic toast).
- **Media player** with video/audio, play/pause, ±10s, timeline scrub, loading/error. Playback is simulated; see provenance.
- **Load more** paginated state with FAB suppression so the plain `Load more` footer is the single primary action; no remaining-count promise (cursor API only).
- **Library stats strip** (`128 files · 4.6 GB`, trash count/size, versions count/size) using live trash count.
- **Skipped by design:** explicit upload `PAUSED`/`CANCELED` UI — shared `UploadState` has the values, but current `UploadManager` never produces them. `QUEUED` is transient. No fake pause/cancel controls were added, and no persistent upload history or Dismiss action.

## Liquid Glass (iOS 26/27) — system chrome only

Per the approved decision:

- **Glass is limited to system chrome:** floating tab bar on iPhone, glass sidebar + toolbar capsule + row-anchored popover on iPad (the HTML mock approximates the popover with a right-edge panel), glass toolbar buttons, sheets, dialogs, segmented control, and dark glass controls over the Image/Media mattes.
- **Foundry content stays solid:** ground, ledger rows, type tiles, search field, editor, stats strip and Pour Line are never glassed.
- **iOS 16 minimum:** native plan uses `#available(iOS 26, *)` (or SDK-equivalent); iPhone/iPad on iOS 16–25 get standard system bars, sheets and materials with the same layouts. The HTML mock previews the iOS 26/27 glass chrome.
- **Tinted / Clear:** the **iOS glass chrome** control previews both ends of the iOS 27 appearance range. Clear uses lower-alpha glass and must be checked for contrast; native builds rely on system Liquid Glass and support Reduce Transparency, Increase Contrast and Reduce Motion.
- The glass in HTML is an approximation (`backdrop-filter` + 1px rim + inner highlight + shadow) to review hierarchy; production must use native SwiftUI/UIKit components, not hand-rolled glass.

## Tablet / iPad

- **Device selector → Tablet** renders the 1170 × 810 reference canvas.
- **Android tablet:** 92px navigation rail, two-pane folders/files ledger, two-column search, two-column Connect, full-width media stage, 840px readable Library/Transfers column, FAB inside content.
- **iPad:** floating Liquid Glass sidebar (`.sidebarAdaptable` in native), glass toolbar capsule, two-pane Files, two-column search/Connect, 392px right-edge panel approximating the native row-anchored popover, solid Foundry Connect form, wider stats strip and media stage.
- **Compact widths** (Split View / Slide Over on iPad, multi-window/foldable on Android) map back to the phone structure — size classes, not device-model checks.

## Key flows to exercise

1. **Create, rename, delete, restore:** Files → New folder → try `projects` (duplicate error) then `archive-2026`; open it, create `2027` inside the empty folder. Row menu on `README.md` → Rename → `GUIDE.md`; rename `design` → `visual-design` (its children and favourite follow). Row menu on `release-notes-v2.4.md` → Move to Trash → Library shows trash count 3 → Trash tab → Restore → item is back in Files.
2. **Archives:** row menu on `projects` → Download ZIP; row menu on `site-backup.tar.gz` → Extract here → `site-backup` folder appears.
3. **Media:** row menu on `chicago-timelapse.mp4` → Play video → press play, wait, seek +10s, toggle Audio, try Loading/Error → Back.
4. **Act on a file:** row menu on `README.md` → Add to favourites → Library Favourites; Version history → Versions pre-filled → Restore v11 → confirm.
5. **Pagination + upload:** Files → state **Load more** → Load more; back to Default → Upload → tap ticker → Transfers → Retry failed upload.
6. **Platform/device review:** compare Files on Android Phone / iOS Phone / Android Tablet / iPad, Light/Dark, glass Tinted/Clear, and every state chip.

## Verification evidence

Verified in headless Chrome via Playwright. Review screenshots were captured locally for QA but are intentionally not committed (generated artifacts are ignored under `design/shots/`).

- **Interaction suites:** **71** core assertions + **58** extended assertions = **129 passing** after the spec-alignment pass.
  - Core: navigation, breadcrumb, editor edit/save/discard/conflict/reload, action sheet (file/folder, Android/iOS), favourites (state/pip only — no optimistic toast), versions, search, image viewer, upload start/ticker/badge/retry, active/failed-only Transfers (two-cell summary, no Finished/Dismiss/CAST), trash restore/purge, connect/help/error/loading, disconnect, iOS segmented control isolation.
  - Extended: `Folder · modified` metadata, Try-again-only error state, offline banner, plain Load more footer, new folder + duplicate/path validation + empty-folder creation, rename file/folder/children/favourites, Move to Trash + stats + restore, Download ZIP, Extract here (folder appears without optimistic toast), media video/audio/loading/error/play/pause/seek/back, iOS glass tab bar/tools/tones, Android tablet rail/two-pane/two-column search/library/transfers/connect, iPad glass sidebar/two-pane/solid Connect form/popover panel, accessible names and ≥ 44px targets across **2 platforms × 2 device classes × 8 interactive screens**.
- **Console/page errors:** 0 in both suites.
- **Responsive checks:** no page overflow in phone or tablet mode at 1600, 1440, 1280, 1120, 1024, 900, 820, 768, 600, 430, 390, 360; device scales to fit 360/390px viewports.
- **Design detector:** Impeccable detector clean (0 findings).
- **Contrast:** AA pairs recorded in `DESIGN.md` §2; glass chrome is a visual preview, native contrast must be re-verified on device for Tinted/Clear and accessibility settings.
- **Limits:** HTML only, not Compose/SwiftUI. ExoPlayer/AVPlayer, Liquid Glass materials, sidebar adaptation, PiP and dynamic type are simulated or specified, not executed natively. iOS still needs macOS/Xcode 27 to compile and verify.

## Files

```
PRODUCT.md                         Current product truth + approved iOS/tablet decisions
DESIGN.md                          Foundry system + Liquid Glass policy + native/tablet handoff
design/audit.md                    Updated audit of the incumbent UI (current feature set)
design/README.md                   This review guide
design/mock/index.html             Interactive prototype (inline CSS + JS, no external requests)
design/mock/fonts/                 Self-hosted Barlow, Barlow Condensed, DM Mono (OFL, woff2)
design/mock/assets/sample-photo.jpg  Lorem Picsum sample (ID 1067) — image viewer + video poster
```

`PRODUCT.md`, `DESIGN.md` and `design/` (HTML mock, fonts, JPEG asset, docs) are design-phase files. Review screenshots and the `.impeccable/` working directory are intentionally excluded via `.gitignore` and are not committed. The approved port also modifies/creates files under `androidApp/**` and `iosApp/**` (fonts, theme, components, screens, overlays, project/resources). Shared KMP code, root Gradle files, OpenAPI and backend contracts were not modified. Check `git status` before committing.

## Provenance / substitutions

- **Skills used:** `impeccable`, `design-audit`, `bencium-controlled-ux-designer`; MotionSites is not installed, so its public Web Builder workflow informed the screenshot-and-fix QA discipline and motion taste rules. No MotionSites landing-page reference design or media was used.
- **Apple guidance consulted:** Liquid Glass and Adopting Liquid Glass (Apple Developer Documentation), HIG Materials and Tab bars, and current iPadOS 26/27 sidebar/tab guidance plus community notes on the iOS 27 Tinted/Clear appearance.
- **Fonts:** Barlow / Barlow Condensed (Jeremy Tribby) and DM Mono (Colophon Foundry), SIL Open Font License.
- **Sample photo / poster:** `sample-photo.jpg` is a 1600 × 1100 Lorem Picsum sample; replace before production. Media playback is simulated (no real audio/video stream bundled).
- **Data:** server URL, token, files, sizes, timestamps, versions, trash, stats and uploads are synthetic.
- **Emblem:** clipped-square "R" with rivet dot is a new proposal; plan layered Icon Composer treatment for iOS 26/27.

## Implementation status (post-approval)

Two UI-only sessions implemented the approved design in parallel.

### Android — implemented, built, tested, emulator-checked

- `androidApp/**` only: Foundry theme/tokens, bundled Barlow/Barlow Condensed/DM Mono TTFs, 46 Material Symbols Rounded icons, shared Foundry components/overlays, root shell (phone bottom bar / tablet 92dp rail), Files actions + New folder/Rename/Move to Trash, Load more, Editor/Image/Media (ExoPlayer), Transfers, Library stats+versions, Connect, dark launcher/window colours.
- **Verified:** `.\gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug` → BUILD SUCCESSFUL; shared suite 44 tests, 0 failures, 0 errors. Emulator smoke checks on Pixel_9a and Tablet_10 (light/dark, Files/ticker/sheets/dialogs/editor/image/HLS media, Transfers, Library, tablet rail/two-pane/action panel/Connect). Emulator screenshots were captured for QA but not committed.
- **Not runtime-executed:** live upload Retry/success/completed, New folder/Rename creation, Extract/Download ZIP, favourite toggle, Trash restore, version restore row, editor 412 reload (wired/compiled/static-reviewed only because the test server data does not cover them without mutating host data).
- **Aligned behavior/limits:** plain Load more (cursor only), `Folder · modified` (no child count in DTO), Try-again-only error state (cached fallback is the offline banner), and no optimistic create/rename/delete/extract/favourite toast are now the documented spec, not deviations. Help link is its own 48dp target row (accessibility tradeoff).
- **Polish applied:** editor hardware Tab now inserts two spaces at the selection/range via `TextFieldValue` + `onPreviewKeyEvent`; `:androidApp:assembleDebug` compiles. Not yet runtime-exercised on an emulator.
- **Follow-up cleanup:** Transfers still carries the initial port's transient/UI-local Finished section + Dismiss action (shared `UploadManager` prunes completed tasks, so it is normally unreachable). Remove that UI in the next native pass to match the updated two-cell spec.

### iOS / iPadOS — authored, statically checked, awaiting macOS/Xcode 27

- `iosApp/**` only: `Theme.swift`, `FoundryComponents.swift`, `FilesView.swift`, `LibraryView.swift`, `TransfersView.swift`, `ViewerViews.swift`, bundled Barlow Condensed + DM Mono TTFs with OFL licences, `Foundry*.colorset` assets, rewritten `ContentView.swift`, UI-only `BrowseViewModel.swift` extensions, updated `Info.plist`/`project.pbxproj`; iOS 16.0 minimum and device family `1,2` preserved.
- **Verified statically:** all 9 Swift files parsed with tree-sitter-swift (0 syntax errors); symbol/asset-name/project-file integrity checks passed; no compiler or Simulator ran.
- **Still required:** compile and run on macOS/Xcode 27 (iPhone + iPad, light/dark, Tinted/Clear glass, Reduce Transparency, Increase Contrast, Reduce Motion, Dynamic Type XL, Split View, AVPlayer/PiP). Watch the `#available(iOS 26.0, *)` media glass block, `sidebarAdaptable` + `tabBarMinimizeBehavior` branches, UIKit editor surface and alert text-field behaviour.
- **Polish applied (pending Xcode 27 compile):** `FoundryAppearance` now observes `UIContentSizeCategory.didChangeNotification`, re-applies the Barlow Condensed scaled large-title attributes and refreshes existing navigation bars without replacing their system background/glass configuration. Library feedback parity with Android added: `Deleted <name> forever`, `Restored version v{n}`, and `Removed <name> from favourites` on Favourites remove only.
- **Aligned behavior/limits:** app icon artwork still empty; no optimistic snackbars for create/rename/delete/extract (matches spec); row-anchored 392pt iPad popover and solid iPad Connect panel match the corrected spec; iOS 16–17 iPad falls back to the standard tab bar instead of a sidebar; Files error state uses Go to Root for deep folders (cached case is the offline banner).
- **Follow-up cleanup:** Transfers still carries the initial port's transient/UI-local Finished section + Dismiss action; remove it with the Android cleanup in the next native pass. MacOS/Xcode 27 compile, Simulator QA and app icon remain required.
