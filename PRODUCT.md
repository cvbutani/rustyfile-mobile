# Product

<!-- impeccable:product-schema 1 -->

## Platform

adaptive

## Users

People who run or use a self-hosted RustyFile server and want to reach their files from an Android phone or tablet, or from an iPhone or iPad. They are usually away from a desk: checking a document, finding a file, uploading a photo or archive, extracting a backup, playing a recording, or recovering a previous version. The job is to get in, act on the right item, and get out without fighting the interface, whether they are holding a phone one-handed or working on a tablet at a desk.

## Product Purpose

RustyFile Mobile is the native mobile and tablet client for the RustyFile backend. It lets a signed-in user browse directories, search, read and edit text files, preview images, play audio and video, download files and folders, extract archives, create folders, rename and move items to trash, queue resumable uploads, and manage favourites, recent files, trash, version history and server storage stats. Success means the common file task takes one or two obvious taps, works offline with cached listings, scales to tablet layouts, and never loses an edit or an upload.

## Positioning

A private, self-hosted file client with shared Kotlin logic and true native UI on both platforms. The client talks directly to the user's own RustyFile server using a personal API token; uploads are persisted and resumable, text saves are conflict-safe through ETags, media uses short-lived signed URLs/HLS, and archive and file mutations happen on the server.

## Operating Context

- Authentication uses a server URL plus an `rf_` personal API token created in the RustyFile web UI under Settings → API Tokens. The mobile app does not implement user login, password, 2FA, refresh, logout or token management endpoints.
- The token is validated with `GET /api/fs` before being stored in the Android Keystore (AES-GCM) or the iOS Keychain.
- Browsing, search, mutations, archives, media signing, uploads and Library data all depend on the configured server.
- Delta sync and a local SQLDelight cache keep listings available; an offline fallback can show cached files. Android runs sync through WorkManager (15-minute periodic + on-demand); iOS uses `BGTaskScheduler` (`com.sonicstarsolutions.rustyfiles.app.refresh`).
- Uploads use TUS 1.0.0 chunks (8 MiB, sha256 checksum), survive process death, and can be retried or removed. Android runs uploads in a foreground WorkManager worker with a notification channel; iOS uploads continue in-process / `BGProcessingTask` (true background URLSession uploader is a follow-up).
- Text saves send `If-Match` with the ETag; HTTP 412 means the file changed elsewhere and must be reloaded before editing.
- Media: video plays over a signed HLS playlist; audio plays over a short-lived signed media URL. iOS declares background audio.
- The repo is built on Windows for Android; the SwiftUI side is authored and targets iPhone + iPad (`TARGETED_DEVICE_FAMILY = "1,2"`, all orientations on iPad), but has never been compiled on macOS.
- iOS deployment target is **16.0**. On iOS 26/27 devices the app adopts system Liquid Glass chrome; iOS 16–25 keeps standard system chrome/materials. The HTML mock previews the iOS 26/27 glass chrome and includes a Tinted/Clear glass-tone switch.

## Capabilities and Constraints

Current mobile capabilities the mock and native port must preserve:

- **Auth:** connect with server URL + API token, validation/loading/error, help sheet, disconnect + confirm, Keystore/Keychain storage note.
- **Files:** browse directories with breadcrumbs and a directory listing; pagination with a plain "Load more" (the cursor API exposes no remaining count); debounced name search with highlighted matches and result count; refresh; cached offline fallback. Folder rows read `Folder · modified` because `FileEntryDto` carries no child count; file rows read `size · modified`.
- **File actions:** Open (folder / text editor / image / video / audio), Download, Download ZIP for folders, Extract here for `.zip` / `.tar.gz` / `.tgz`, New folder, Rename (file or folder, children follow), Move to Trash with confirmation, Add/Remove favourite, Version history shortcut.
- **Editor:** load/edit/save text; Save disabled while clean; ETag conflict (HTTP 412) banner with Reload; discard guard on Back.
- **Image viewer:** full-screen dark matte image preview with favourite/download and loading/error states.
- **Media player:** video over signed HLS URL, audio over signed media URL, loading/error states, transport controls (play/pause, ±10s, scrub), download.
- **Uploads:** persisted TUS queue with uploading and failed rows (full error text, Retry, Remove), a two-cell Uploading / Needs attention summary strip, compact Pour Line ticker on Files and a Transfers badge. Completed uploads are pruned by `UploadManager` (leaving the queue immediately) and confirmed with an `Upload complete · <name>` snackbar; there is no persistent Finished history or Dismiss action (`UploadManager` has no dismiss API). `UploadState.PAUSED` and `CANCELED` exist in shared code but are not produced by the current `UploadManager`, so no pause control is invented. `QUEUED` is transient.
- **Library:** server storage stats strip (files + total bytes, trash count + bytes, versions count + bytes); Favourites (add/remove, open); Recent (open, favourite); Trash (restore, delete forever with confirmation); Versions (load by path, restore with confirmation, pre-filled from file actions; manual path entry remains). Version `CURRENT` is inferred from the list order because `VersionDto` has no current flag.
- **Feedback:** mutations are non-optimistic — create folder, rename, move to trash and extract show no success toast; the refreshed ledger is the confirmation and failures appear in the Files error/offline banner. Downloads, editor save/reload and Library actions (Trash restore, Delete forever, version restore, remove favourite from Favourites) show transient confirmations on Android and iOS. Favourite toggles from Files, Image viewer or Recent update the star/pip state immediately without a toast.
- **Tablet / iPad:** Android navigation rail on expanded widths; iPad tab bar adapts to a sidebar (`TabViewStyle.sidebarAdaptable`); Files uses a two-pane folders/files ledger on tablets; Libraries keep a readable measure with a wider stats strip; Connect becomes two-column; editors and media use the larger stage. Compact Split View / multi-window widths fall back to the phone layout.
- **iOS Liquid Glass (user-approved):** system chrome only — floating tab bar, toolbar buttons/groups, sheets, menus, alerts, search and system media controls take Liquid Glass on iOS 26/27 via native components. Foundry content (backgrounds, ledger rows, type tiles, editor, stats, Pour Line) stays solid on both OS generations. No hand-rolled glass cards. Plan for Clear/Tinted appearance, Reduce Transparency, Increase Contrast and Reduce Motion.
- **Explicitly out of scope now:** biometric app lock, localisation, collaborative editing, drag-and-drop uploads, share extension, true iOS background URLSession uploader, and backend web-only account flows (setup, login/password, 2FA, token management, SSE events, raw thumbnail browsing).

## Brand Commitments

- Name: RustyFile Mobile.
- User-approved visual direction: **Foundry** — warm graphite, oxidized rust-orange accent, pale zinc ground; industrial archive / workshop field-manual mood; Barlow Condensed display, Barlow UI, DM Mono paths and metadata.
- User-approved platform stance: **adaptive native in one shared visual world** — Material 3 structure on Android, HIG/SwiftUI structure on iOS. On iOS 26/27, Liquid Glass belongs to the system functional layer only; Foundry stays in the content layer. iOS 16 remains the minimum deployment target.
- User-approved device scope: phones **and** tablets (Android tablets, iPad), with size-class-driven layouts rather than stretched phone UI.
- Signature move: the **Pour Line** upload gauge.

## Evidence on Hand

- Repository README, `openapi/openapi.json`, shared Kotlin, Compose UI and SwiftUI source.
- Current app features were re-checked after commits `3bfdb50`, `f2ac99b` and `08deceb` added file actions, archives, media playback, stats and iOS parity status.
- Incumbent design audit: `design/audit.md`.
- Interactive mock: `design/mock/index.html`; design system: `DESIGN.md`; review guide: `design/README.md`. Review screenshots are generated locally for QA and intentionally not committed.
- The mock uses synthetic server/file data and one sample photo (`design/mock/assets/sample-photo.jpg`) from Lorem Picsum, used for the Image viewer and as the simulated video poster. Real media playback is not present in the HTML prototype; transport controls are simulated.
- No real brand assets exist beyond the app name and generic launcher foreground; the prototype's clipped-square "R" emblem is a proposal.

## Product Principles

1. **File first, chrome second.** Every screen makes the current location, file identity and next action readable in one scan.
2. **Truthful native platforms.** Android behaves like Material on phone and tablet; iOS behaves like SwiftUI/HIG, including Liquid Glass chrome on iOS 26/27 and standard system fallback on iOS 16–25.
3. **Phone and tablet are different postures.** Restructure for width: rails, sidebars, two-pane ledgers and two-column forms; compact multi-window widths use the phone structure.
4. **Nothing is lost.** Edits guard against conflict and discard; uploads expose resume, retry and failure; deletion goes to Trash with confirmation; permanent delete confirms.
5. **State is part of the design.** Loading, empty, offline, error, saving, conflict, searching, no matches, paginated and extracting states get the same craft as the happy path.
6. **One signature move.** The Pour Line carries transfer progress and state; everything else stays quiet.

## Accessibility & Inclusion

- WCAG 2.1 AA contrast: body text ≥ 4.5:1, large text and UI components ≥ 3:1. Glass chrome must keep text/icon contrast on Clear and Tinted tones over light and dark content.
- Touch targets: 48 × 48 dp on Android, 44 × 44 pt on iOS, including tablet layouts.
- iOS respects Dynamic Type, Reduce Motion, Reduce Transparency and Increase Contrast. Android respects system font scale, Remove animations and high-contrast/tonal contrast where available.
- Icons always pair with labels or accessible names; state is never conveyed by colour alone.
- HTML prototype supports keyboard focus rings, Enter/Space on rows, Escape to close overlays, slider arrow keys for media position, and dialog Enter-to-confirm.
