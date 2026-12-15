# RustyFile Mobile — Design Audit of the Incumbent UI

Evidence: source review of `androidApp/src/main/kotlin/app/rustyfile/android/ui/`, `shared/src/commonMain/kotlin/app/rustyfile/shared/` and `iosApp/iosApp/ContentView.swift` after commits `3bfdb50`, `f2ac99b`, `08deceb` (file actions, archives, media playback, stats, iOS parity status). No Android emulator or macOS Simulator was available on this machine, so findings come from code and Material/HIG defaults, not captured device screenshots. No app source was modified by this design phase.

---

```
DESIGN AUDIT RESULTS

Overall Assessment: The app is now feature-rich — browsing, search, file mutations, archives, media playback, uploads, library and stats all exist — but the UI is still largely stock Material/SwiftUI with a phone-only structure. Six text buttons now share the Browse toolbar, file actions are hidden in inconsistent row menus, media and stats are bare, tablets/iPads get a stretched phone layout, and iOS 26/27 Liquid Glass is not deliberately adopted. It needs the structural and visual pass documented in DESIGN.md rather than more controls on the same toolbar.

────────────────────────────────────────────

PHASE 1 — Critical
(Visual hierarchy, usability, responsiveness, or consistency issues that actively hurt UX)

- Browse / top toolbar: Six text buttons (UP, REFRESH, UPLOAD, NEW DIR, LIBRARY, DISCONNECT) sit in one row above content; primary Upload, destructive Disconnect and navigation compete. → Move navigation to bottom bar (phone) / rail or sidebar (tablet), keep New folder as a top-bar icon, put Refresh/Disconnect in overflow, give Upload one primary control (Android FAB, iOS toolbar +). → Restores content hierarchy and removes mis-tap risk.
- Navigation / destinations: Library opens as a pushed screen with BACK on both platforms; Transfers is not a destination at all (uploads live in Browse). → Three persistent destinations (Files, Library, Transfers) with native phone/tablet navigation shapes. → Uploads and Library become first-class and discoverable.
- Tablet / iPad: Layouts are phone Columns/LazyColumns stretched across the window. Android has no size-class branching or navigation rail; iOS targets iPad (`TARGETED_DEVICE_FAMILY = "1,2"`, all orientations) but uses the same stack/list; sheets and menus do not become popovers. → Window-size-class layouts: Android NavigationRail + two-pane Files; iPad `sidebarAdaptable` navigation + two-pane Files; two-column search and Connect; readable max-width lists; phone structure in compact Split View. → A stretched phone UI on a 1170px canvas wastes space and looks unfinished.
- File actions: Android row `DropdownMenu` and iOS `EntryActionMenu`/swipe actions expose different orders and omit a primary Open/Play entry; actions are hidden behind a `⋮` TextButton/context menu. Extract here appears only for some archive names; Download ZIP/Rename/Delete are scattered; destructive Delete sits beside normal actions without a shared visual language. → One capability-driven action sheet: Open/Play, Download / Download ZIP / Extract here, Rename, Favourite, Version history, separator, Move to Trash; confirm Move to Trash. → Users must be able to predict where actions live on both platforms.
- Versions: Android/iOS still require typing a path into a field; file actions do not jump to history. → Add Version history action that pre-fills and loads the path; keep manual entry. → A recovery task should not depend on remembering full paths.
- Uploads: Android still shows up to three inline rows inside Browse, truncates `task.error` to one line, and has no Retry or Remove; iOS has a separate panel with byte counts, Retry and Remove. → One Transfers screen with summary strip, Pour Line, full failure reason, Retry/Remove/Dismiss on both platforms, plus a compact ticker on Files. → Hidden failure causes make resumable uploads feel unreliable.
- Media player: Android `MediaScreen` and iOS `MediaPlayerView` are only a `BACK` label plus raw path above a bare ExoPlayer/AVPlayer; loading is a centered spinner and errors are red text. → Dark Foundry media surface with filename, HLS/Audio tag, download, poster/audio plate, glass transport bar, loading/error states with Try again; use system players for real playback controls. → Playback is now a core feature and cannot look unfinished.
- Dialogs / New folder, Rename, Delete: Android uses default `AlertDialog` + `OutlinedTextField`; iOS uses default alerts. No inline validation for duplicate names or `/`; naming feedback is unclear; destructive wording differs. → Foundry form dialog with prefilled name, confirm disabled when blank, inline validation, Enter-to-confirm; "Move to trash?" and "Delete forever?" with explicit recovery/permanence copy. → File mutations are frequent; errors must be explained at the field, not after dismissal.
- Empty / loading / error states: Bracketed strings (`[ EMPTY DIRECTORY ]`, `[ NO RESULTS ]`, `[ NO FAVORITES ]`, `[ TRASH IS EMPTY ]`, `[ NO VERSIONS ]`) and bare spinners/CircularProgressIndicator remain. → Icon tile, plain headline, one sentence, one recovery action; skeleton rows for loading; offline banner over cached ledger. → Users cannot tell empty data from failure or know the next step.
- iOS 26/27 Liquid Glass: iPhone/iPad UI uses default opaque/custom layout choices rather than deliberately adopting system Liquid Glass chrome. With iOS 27 SDK builds, system bars/sheets/menus adapt automatically; any custom bar backgrounds fight the floating tab bar, scroll-edge effects and glass legibility. → Remove custom bar backgrounds and use native `TabView`/toolbar/sheet/confirmationDialog/alert/AVPlayerViewController; keep Foundry solid in content; gate by availability with iOS 16–25 fallback. → Native trust and legibility depend on using the system material correctly.

Review: These are structural failures in navigation, discoverability, tablet use, and platform chrome. They must be fixed before colour/type refinement.

────────────────────────────────────────────

PHASE 2 — Refinement
(Spacing, typography, colour, alignment, iconography that elevate the experience)

- Theme.kt / all screens: Stock Material blue (`#2F5DA8` / `#ADC6FF`), missing explicit secondary/status roles; no brand. → Foundry light/dark tokens in DESIGN.md §2, rust as single action colour, real ok/warning/danger roles. → Identity and consistent state meaning.
- Typography: Default Roboto/SF hierarchy, uppercase buttons/labels (`CONNECT`, `SAVE`, `LOAD`, `RESTORE`, `DIR`, `FILE`, `UP`, `NEW DIR`), no tabular numerals. → Barlow Condensed display, Barlow/SF UI, DM Mono paths/sizes/timings; title case for buttons; uppercase only for short ledger labels. → Faster scanning and a recognizable voice.
- Row grammar: Android `DIR`/`FILE` 48dp column + raw MIME strings; iOS `DIR`/`FILE` 38pt column + MIME + optional path; no video/audio visual distinction. → One ledger row: type tile (folder/text/image/video/audio/archive/file), basename, one metadata line, favourite pip, folder chevron, row menu. → Cross-platform consistency.
- Breadcrumbs / search: `crumb.name.uppercase()` TextButtons with 16dp padding; iOS adds a separate Clear text button beside the search field; Android uses trailing X. → DM Mono breadcrumb rail with current rust segment and 44px targets; single 48px search field with 44px icon clear. → Deep paths and filtered state stay legible.
- Editor: Android full-screen `OutlinedTextField`, iOS `TextEditor`; no line numbers, dirty state, or syntax tone; Android Save is enabled even when clean. → Foundry editor surface with line-number rail, syntax palette, Save disabled until dirty, status strip and conflict banner with Reload. → Editing becomes a tool, not a text box.
- Stats (Android/iOS Library): two tiny caption rows with raw formatting (`${stats.files} FILES · bytes`, trash/versions bytes; iOS mixes caption/caption2) — easy to miss and inconsistent between platforms. → Three-cell ledger strip under tabs, DM Mono 11 labels + 13–14.5 values, tabular numerals, responsive width on tablet. → Stats read as server data, not stray text.
- Media controls/info: Raw path only; no dimensions/stream tag; no audio vs video differentiation. → Top bar with filename, HLS/Audio tag, download; video poster or audio spec plate; transport bar with filename, HLS·1080p/Audio·128kbps, timeline and ±10s controls. → Media feels intentional and inspectable.
- Login: Default title/fields/paragraph with no brand or platform-specific security note; helper text placement differs. → Emblem + condensed headline, labelled icon fields, inline token help sheet, loading/error, Keystore/Keychain note, two-column tablet layout. → Trustworthy first run.
- Image viewer: Android `BACK` + raw path; iOS hand-built row; no dimensions, size, favourite or download. → Dark matte viewer with glass/solid controls and metadata bar. → Uses the screen for inspection.
- Android vs iOS Library controls: Android `TabRow` + uppercase `UNSTAR`; iOS segmented picker + `Unstar/Star`; both use plain text buttons for trash actions. → Underlined Material tabs / iOS glass segmented control; icon favourite; Restore + danger Delete buttons. → Platform-native controls without divergent row grammar.

Review: These refinements depend on the Phase 1 structure and tokens. They lift the app from “functional demo” to a coherent product without changing capability.

────────────────────────────────────────────

PHASE 3 — Polish
(Micro-interactions, transitions, empty/loading/error states, dark mode, subtle details)

- Motion: No authored transition or progress language; spinners for page load and saving alike; no Reduce Motion plan. → Pour Line signature for uploads; 120ms press, 240ms screen, 320ms sheets, 200ms dialogs, native Liquid Glass motion on iOS 26/27; Reduce Motion fallbacks everywhere. → Purposeful, platform-true feedback.
- Dark mode: Quick Material scheme swap, untested against new actions/media/stats states. → First-class Foundry dark palette with bright rust and dark on-accent text; verify sheets, glass, media, dialogs. → Dark mode is a primary evening usage scene.
- Notices: Only a single NoticeBanner with an OK button carries download/archive/extract/notice feedback. → Snackbars for transient confirmation; banners reserved for persistent offline/error. → Non-blocking, immediate feedback.
- Empty-state copy: Bracketed labels give no guidance. → Headline + one sentence + one action (“Clear search”, “Browse files”, “Upload a file”). → Turns dead ends into guided moments.
- Accessibility: No explicit 44/48 target checks, icon naming, slider roles, or focus system beyond defaults; upload errors rely on colour + truncation; Liquid Glass needs Clear/Tinted + Reduce Transparency/Increase Contrast tests. → Use DESIGN.md §10; semantic roles, AA contrast pairs, visible focus, non-colour state cues, 44/48 targets, Dynamic Type/font-scale passes. → Launch quality.
- Numbers/dates: Android `formatBytes` uses `String.format` without `Locale`, trash/versions show raw bytes (`18240 B`), dates use default `SimpleDateFormat`. → Locale-aware formatting, human units (`18 KB`), DM Mono tabular numerals. → Removes small rough edges for non-US locales.
- Brand details: Generic launcher foreground; `⋮` text glyph used as menu icon. → Clipped-square R emblem + rivet, proper icon set; layered Icon Composer icon for iOS 26/27 with flat fallback. → Recognizable icon and app identity.
- Tablet/pointer polish: No hover/focus for trackpad or hardware keyboards, no two-column search/Connect, lists stretch edge to edge. → Restructure per DESIGN.md §9; add pointer hover/focus, keyboard shortcuts (⌘S, ⌘F) as follow-ups. → Tablets feel like first-class devices.

Review: These details accumulate into a premium feel; they should follow the approved tokens and structure so they are implemented once.

────────────────────────────────────────────

DESIGN_SYSTEM UPDATES REQUIRED

- Colour: Foundry light/dark role sets + iOS glass chrome tokens (tinted/clear) from DESIGN.md §2.
- Typography: Barlow Condensed 600/700, Barlow 400/500/600, DM Mono 400/500; display/UI/data roles and native mappings (§3).
- Spacing/shape: 4pt scale, 68/66 phone rows, 72 tablet rows, 36 type tile, radii set, emblem/FAB cut-corner clip shapes, glass capsule/sidebar/popover geometry (§4).
- Components: TypeTile, LedgerRow, PourLine, UploadTicker, BottomNav, NavigationRail, GlassSidebar, StatsStrip, LoadMoreFooter, MediaPlayerBar, Banner, EmptyState, ActionSheet, FormDialog (New folder/Rename), ConfirmDialog, Snackbar, OverflowMenu, Tabs/SegmentedTabs, EditorSurface (§7).
- Motion: duration/easing table, native glass motion ownership, Reduce Motion fallbacks (§8).
- Icon mapping: prototype glyphs → Material Symbols Rounded / SF Symbols including New folder, Rename, ZIP, Extract, Play/Pause, ±10s, Music/Video (§6).
- iOS 26/27 policy: system chrome only; iOS 16 minimum + availability fallback; Tinted/Clear and accessibility appearance states (§9–§10).
- These updates must be approved before app implementation begins; DESIGN.md is the candidate source of truth.

────────────────────────────────────────────

IMPLEMENTATION NOTES FOR BUILD AGENT

Android (Jetpack Compose, after approval)
- `ui/theme/Theme.kt`: replace `LightColors`/`DarkColors` with Foundry `ColorScheme` roles (DESIGN.md §2); add `FoundryTypography` (sp) and `FoundryShapes`; remove raw colour literals from screens; Dynamic Color off by default. Add fonts under `res/font/`.
- `MainActivity.kt`: replace `showLibrary` two-screen switch with root shell `topLevel: Files | Library | Transfers` + detail overlay routes (`Editor`, `Image`, `Media`); use `WindowSizeClass` to choose bottom navigation bar (compact) or 92dp `NavigationRail` (medium/expanded); Disconnect lives in Files overflow → confirm dialog → `authRepository.clear()`.
- `ui/browse/BrowseScreen.kt`: delete the six-button toolbar (lines ~158–169); add top app bar (title, New folder `create_new_folder`, overflow `more_vert`), DM Mono breadcrumb rail, 48dp search, ticker slot, ledger or two-pane tablet layout, extended FAB only when list state is full/populated, Load more footer. Replace `EntryRow` `DIR`/`FILE` + MIME with TypeTile + basename + human metadata. Replace row `DropdownMenu` (`Rename`, `Delete`, `Download`, `Download ZIP`, `Extract here`) with capability-driven action sheet also containing primary Open/Play, Add/Remove Favourite, Version history, and separated Move to Trash. Add New folder/Rename form `AlertDialog` with inline validation; Delete confirm copy "Move to trash?" naming Library → Trash. Wire existing `onCreateDirectory`, `onRename`, `onDelete`, `onDownload`, `onDownloadArchive`, `onExtract`; add `onOpenVersions(path)` callback to prefill Library. Replace bracket empties with `EmptyState` and spinner with skeleton rows. Keep state-holder signatures.
- `ui/browse/ViewerScreens.kt`: replace `EditorScreen` OutlinedTextField with Foundry editor (detail bar, 42dp line-number gutter, DM Mono 13/21, DM Mono syntax palette, Save enabled only when dirty, 412 banner + Reload, discard dialog, status strip). Replace `ImagePreviewScreen` chrome with dark matte + metadata bar. Restyle `MediaScreen`: dark matte top bar (filename, HLS/Audio tag, download) and keep ExoPlayer `PlayerView` (`HlsMediaSource` video / `ProgressiveMediaSource` audio) for system transport controls; add loading/error states with Try again.
- New `ui/transfers/TransfersScreen.kt`: observe `uploads`; two-cell Uploading / Needs attention summary strip; Uploading and Needs attention sections; `PourLine`; full error copy; Retry (`uploadManager.retry(id)` + `UploadWorker.enqueue`) and Remove (`uploadManager.remove(id)`); completed tasks are pruned from the queue and confirmed with a snackbar — no persistent Finished section or Dismiss action; ticker on Files; badge = uploading + failed, hidden on empty state. Do not add pause controls.
- `ui/library/LibraryScreen.kt`: top-level `Library` header; title-case Material tabs; 3-cell stats strip from `LibraryUiState.stats` under tabs; Foundry rows; Trash Restore + danger Delete icon buttons, Delete shows `AlertDialog` before `onPurgeTrash`; Versions accepts optional `initialVersionsPath` to prefill and call `onLoadVersions`; restore confirms before `onRestoreVersion`; empty states via `EmptyState`. Keep `LibraryStateHolder` API.
- `ui/login/LoginScreen.kt`: brand row, 52sp condensed title, labelled icon fields, token help bottom sheet with 3 steps, 54dp rust primary with loading, Keystore security note, error banner; two-column layout on expanded width.
- New `ui/components/FoundryComponents.kt` and `FoundryOverlays.kt` (+ tablet shell helpers): TypeTile, LedgerRow, PourLine, UploadTicker, StatsStrip, plain LoadMoreFooter, Banner, EmptyState, ActionSheet, FormDialog, ConfirmDialog, SnackbarHost. Use Material Symbols Rounded per DESIGN.md §6. `AndroidManifest.xml` keeps no orientation lock; test multi-window/foldable widths.
- Post-approval polish notes: the Android port was completed in a UI-only session and then updated with hardware Tab insertion in `FoundryEditorSurface` (`TextFieldValue` + `onPreviewKeyEvent`, so Tab inserts two spaces at the selection) and spec-aligned copy (`Folder · modified`, plain `Load more`, Try-again-only error state, no optimistic create/rename/delete/extract/favourite toast). The initial port still includes a transient/UI-local Finished/Dismiss state in Transfers; remove it in the next native cleanup to match the two-cell spec. Library feedback parity (`Deleted <name> forever`, `Restored version v{n}`, `Removed <name> from favourites`) is implemented on both platforms; iOS remains uncompiled pending macOS/Xcode 27.

iOS (SwiftUI, after approval; must be compiled on macOS/Xcode 27 before claiming verified)
- Keep `IPHONEOS_DEPLOYMENT_TARGET = 16.0`, `TARGETED_DEVICE_FAMILY = "1,2"`; build with iOS 27 SDK and gate newer APIs with `#available(iOS 26.0, *)` (or SDK-equivalent).
- `ContentView.swift`: replace the Library push with `TabView(selection:)` (Files, Library, Transfers) + per-tab `NavigationStack`; use `.tabViewStyle(.sidebarAdaptable)` so the tab bar becomes the iPad sidebar; use `.tabBarMinimizeBehavior(.onScrollDown)` on iOS 26+. Remove custom bar backgrounds; do not draw glass on content. Files toolbar group: Upload (+), New folder, overflow ellipsis. Replace action menus/sheets with native `.confirmationDialog`/`.sheet`/`.popover` (iPad regular width), `.alert` for confirmations; keep `fileImporter` and full-screen covers.
- Files: extend `EntryActionMenu` to capability ordering (Open/Play, Download/Download ZIP/Extract here, Rename, Favourite, Version history, Move to Trash); wire `requestNewFolder`, `requestRename`, `requestDelete`, `downloadArchive`, `extractArchive`; add inline validation and Enter-to-confirm to name prompts; add Load more footer; build two-pane tablet Files layout using horizontal size class (Folders/Files ledgers), single column in compact.
- Media/Image: replace hand-built `MediaPlayerView` with `AVPlayerViewController` (`UIViewControllerRepresentable`) for system controls on 26/27, PiP, rotation, background audio; keep `MediaScreenState` loading/error + signed HLS/media URL resolution. Image preview keeps dark matte with glass controls on 26/27 and dark fallback on 16–25.
- Editor: inline navigation title = filename with path caption; trailing Save disabled when clean/saving/conflict; monospaced DM Mono editor + line-number gutter; 412 banner + Reload; discard guard.
- `LibraryView`: native segmented picker + 3-cell stats strip (`SystemStatsDto`) + Foundry rows; alerts for purge/version restore; Versions prefill from action sheet; keep `LibraryStateHolder` calls.
- Add `Theme.swift` + shared `FoundryComponents.swift` + semantic colour sets in `Assets.xcassets` (Any/Dark); SF Symbols per DESIGN.md §6; `UIFontMetrics` for Barlow display and system text styles for controls. Provide Icon Composer layered icon for 26/27 with flat fallback.
- Accessibility/appearance: test Tinted + Clear glass, Reduce Transparency, Increase Contrast, Reduce Motion, Dynamic Type XL, iPad Split View/Slide Over widths, phone and tablet both orientations. Re-check contrast on glass over brightest/darkest content.

Verification gates after implementation
- Android: `.\gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug`; emulator screenshots phone + tablet, light + dark, portrait + landscape, font scale 1.3×; test ExoPlayer media, archive extract/download ZIP, rename/new folder/delete, stats, two-pane Files, rail.
- iOS (macOS): build + Simulator screenshots iPhone/iPad, both orientations, Split View widths, light/dark, Tinted/Clear glass, Reduce Transparency, Increase Contrast, Reduce Motion, large Dynamic Type; test tab bar ↔ sidebar, glass toolbar/sheets/popovers, AVPlayer PiP/background audio, edge-swipe back.
- Both: re-check 48dp/44pt targets, full error text, and every state in `design/mock/index.html`.
```
