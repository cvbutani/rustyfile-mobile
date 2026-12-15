# RustyFile Mobile — Foundry Design System

Status: proposed, built and verified in the HTML prototype (`design/mock/index.html`). App code has not been changed. This file becomes the source of truth for the Compose + SwiftUI port once approved.

Mode: **Operate**. Brand lives in type, palette, density, and one signature move; navigation and controls stay native to each platform.

---

## 1. Direction

**The private file server as a well-run foundry.** Dense, exact ledger rows on warm zinc; oxidised rust reserved for action and heat; hairline rules instead of cards; condensed display type over practical UI type over monospaced paths and measurements.

- **Refuses:** Material-blue generic defaults, card-grid cloud drives, decorative glassmorphism and gradients, cream + serif editorial styling.
- **iOS 26/27 Liquid Glass (user-approved):** system chrome only. Native tab bar, toolbar buttons/groups, sheets, menus, alerts, search and media controls render Liquid Glass on iOS 26/27; Foundry backgrounds, ledger rows, tiles, editor, stats and Pour Line stay solid on every OS. iOS 16 is the minimum with standard system chrome/material fallback on iOS 16–25. iOS 27 Clear/Tinted appearance, Reduce Transparency, Increase Contrast and Reduce Motion are supported and must be testable.
- **Signature move — the Pour Line:** upload progress drawn as a rust level in a ticked track with a bright leading meniscus and a quiet heat sweep only while uploading. It appears compactly on Files and fully on Transfers.
- **Personality:** exact, calm, physical. No exclamation marks, no gamification.

---

## 2. Colour tokens

Rust is the only action colour: primary buttons, selected state, active navigation, focus, progress, and favourite/star. Status colours appear only where they carry meaning.

### Light — "Bone & graphite"

| Token | Hex | Role |
|---|---|---|
| `ground` | `#EFEAE1` | App background |
| `surface` | `#F7F4EE` | Rows on press, inputs, sheets, bars |
| `surfaceRaised` | `#E5DFD4` | Tiles, segmented control track, type-tile plates |
| `surfaceSunken` | `#DAD3C6` | Pour Line track, pressed fields |
| `ink` | `#1B1916` | Primary text, icons |
| `inkSecondary` | `#5A534A` | Metadata, body copy on ground |
| `inkTertiary` | `#6B6358` | Placeholders, quiet icons, captions |
| `rule` | `#CFC7BA` | 1px row dividers, borders |
| `ruleStrong` | `#A79E90` | Input borders, handles, ticks |
| `accent` | `#B8431C` | Primary action, selection, focus |
| `accentPressed` | `#9E3715` | Pressed/hover accent |
| `onAccent` | `#F7F4EE` | Text/icons on accent |
| `accentTint` | `rgba(184,67,28,.10)` | Active pill, folder tile, tonal button |
| `ok` | `#356046` | Uploaded, synced, completed |
| `warning` | `#7E5310` | Offline cached |
| `danger` | `#A12F25` | Errors, destructive actions, failed uploads |
| `scrim` | `rgba(27,25,22,.46)` | Sheet/dialog backdrop |
| `snackInverse` | bg `#1B1916` / text `#F7F4EE` | Snackbar |
| `codeSurface` | `#F7F4EE` | Editor background |
| `codeHeading` / `codeKey` / `codeString` / `codeComment` | `#1B1916` / `#993A18` / `#356046` / `#6B6358` | Editor syntax |

### Dark — "Night shift"

| Token | Hex | Role |
|---|---|---|
| `ground` | `#141210` | App background |
| `surface` | `#1B1916` | Sheets, bars, pressed rows |
| `surfaceRaised` | `#24211D` | Tiles, segmented track |
| `surfaceSunken` | `#2F2B25` | Pour Line track |
| `ink` | `#F1ECE2` | Primary text, icons |
| `inkSecondary` | `#B7AEA0` | Metadata, body copy |
| `inkTertiary` | `#9C9385` | Placeholders, quiet icons |
| `rule` | `#342F29` | Dividers |
| `ruleStrong` | `#4A443B` | Input borders, ticks |
| `accent` | `#F27545` | Primary action, selection, focus |
| `accentPressed` | `#FF8A5C` | Pressed/hover accent |
| `onAccent` | `#1B0E08` | Text/icons on accent (dark, not white) |
| `accentTint` | `rgba(242,117,69,.14)` | Active pill, folder tile |
| `ok` | `#86BD96` | Uploaded, synced |
| `warning` | `#E0AE55` | Offline cached |
| `danger` | `#FF8A75` | Errors, destructive, failed |
| `scrim` | `rgba(0,0,0,.64)` | Backdrop |
| `snackInverse` | bg `#F1ECE2` / text `#141210` | Snackbar |
| `codeSurface` | `#181614` | Editor background |
| `codeHeading` / `codeKey` / `codeString` / `codeComment` | `#F1ECE2` / `#F27545` / `#9BC8A9` / `#9C9385` | Editor syntax |
| `pourMeniscus` | `#FFF1E8` | Leading edge (both themes) |
| `pourHeat` | light `#FFD9C6` / dark `#FFD9C6` | Sweep highlight (both themes) |

### iOS 26/27 glass chrome tokens (system functional layer only)

Used only by iOS chrome components in the HTML preview; native builds use system Liquid Glass components (no hand-rolled materials) with these values as the legibility reference.

| Token | Light | Dark | Role |
|---|---|---|---|
| `glassBg` | `rgba(247,244,238,.66)` | `rgba(36,33,29,.62)` | Floating tab bar, toolbar capsule, segmented track, sidebar |
| `glassBgStrong` | `rgba(247,244,238,.84)` | `rgba(36,33,29,.82)` | Glass sheets, dialogs, iPad popover |
| `glassActive` | `rgba(247,244,238,.82)` | `rgba(241,236,226,.13)` | Selected glass pill/segment/sidebar item highlight |
| `glassBorder` | `rgba(27,25,22,.11)` | `rgba(241,236,226,.15)` | 1px refractive rim |
| `glassHighlight` | `rgba(255,255,255,.72)` | `rgba(255,255,255,.10)` | Inner top highlight |
| `glassShadow` | `0 10px 28px rgba(27,25,22,.16), 0 1px 2px rgba(27,25,22,.08)` | `0 12px 30px rgba(0,0,0,.42), 0 1px 2px rgba(0,0,0,.3)` | Float separation |
| `glassBlur` | `blur(22px) saturate(165%)` | `blur(24px) saturate(150%)` | Preview approximation only |
| Clear tone (`data-glass="clear"`) | `rgba(247,244,238,.34)` | `rgba(28,26,23,.32)` | Low-tint end of the iOS 27 appearance slider; media/controls need dimming |
| Clear strong | `rgba(247,244,238,.58)` | `rgba(28,26,23,.58)` | Clear sheets/popovers |

Rules:
- Glass is never applied to ledger rows, type tiles, editor surface, stats strip, Pour Line, search field or Connect form fields.
- Media/image overlays use dark glass (`rgba(24,22,20,.46–.66)` with `#F1ECE2` icons and `.16` rim) independent of theme.
- On iOS 16–25, map glass tokens to opaque system surfaces/materials; layout stays identical.
- Never put glass on glass (no glass button inside a glass sheet card unless it is the single Cancel row).

### Verified contrast (WCAG 2.1)

| Pair | Ratio |
|---|---|
| Light `ink` on `ground` | 14.64:1 |
| Light `inkSecondary` on `ground` | 6.33:1 |
| Light `inkTertiary` on `surface` | 5.39:1 |
| Light `onAccent` on `accent` | 4.96:1 |
| Light `accent` on `ground` | 4.54:1 |
| Light `ok` / `warning` / `danger` on `surface` | 6.57 / 6.11 / 6.49:1 |
| Dark `ink` on `ground` | 15.87:1 |
| Dark `inkSecondary` on `ground` | 8.52:1 |
| Dark `inkTertiary` on `surface` | 5.78:1 |
| Dark `onAccent` on `accent` | 5.58:1 |
| Dark `accent` on `ground` | 6.59:1 |
| Dark `ok` / `warning` / `danger` on `surface` | 8.13 / 8.65 / 7.64:1 |

Never put `inkTertiary` on `ground` for normal text; use `inkSecondary`. `rule` is non-text only.

---

## 3. Typography

| Role | Face | Spec |
|---|---|---|
| Brand display / screen titles | **Barlow Condensed** 600 | Connect title 52/0.94; top-level large title 39/0.94; Android top-bar title 31/1.0; state headline 30/1.02; sheet item name 25/1.05; version number 25/1.0; summary count 30/0.9; wordmark 700, 27, tracking +0.045em |
| UI / body | **Barlow** 400 / 500 / 600 on Android; **SF Pro** system styles on iOS controls | Body 15–16/1.4; row name 16/1.25 weight 500 (Android) or 16.5 weight 600 SF (iOS); button 15–16/600; labels 12–14/500–600 |
| Data / metadata | **DM Mono** 400 / 500 | Paths, sizes, timestamps, counts, breadcrumbs, code, tabs metadata: 9.5–13; tabular numerals for percentages and counts; tracking 0 to +0.085em on uppercase ledger labels |

Rules:
- Buttons use title case, not uppercase. Uppercase is reserved for short ledger/state labels in DM Mono (e.g. `FOLDERS · 4`, `UPLOADING`, `CURRENT`).
- Headline tracking stays between -0.02em and +0.01em; never below -0.04em.
- Paths wrap only by ellipsis at one line; basename stays in the primary row title.
- Self-host all three families in app bundles (OFL). Do not fall back to system display faces for titles.

Native mapping:
- **Compose:** `Typography` with `displaySmall` / `headlineMedium` (Barlow Condensed 600), `titleLarge` / `titleMedium` (Barlow 600/500), `bodyLarge` / `bodyMedium` (Barlow 400), `labelLarge` (Barlow 600), `labelSmall` (DM Mono 500). Sizes in `sp`; respect font scale to 1.3× and reflow rows.
- **iOS:** Barlow Condensed 600 via `UIFont.customFont` scaled with `UIFontMetrics` for top-level titles and state headlines (brand display moments). Controls, body, rows, and metadata use `UIFontTextStyle` (`body`, `callout`, `subheadline`, `footnote`, `caption2`, `headline`) with SF Pro; DM Mono only for path/size metadata with `.monospacedDigit()`. Do not use fixed point sizes for UI controls.

---

## 4. Spacing, shape, elevation

- **Grid:** 4pt base. Scale: 4, 8, 12, 16, 20, 24, 32, 44, 48, 52, 68.
- **Screen gutter:** 16. Card-less ledger rows: 68px tall (Android) / 66pt (iOS), 16 left, 4–6 right, 1px bottom `rule`. 12px gap between type tile and text.
- **Type tile:** 36 × 36, radius 8, 1px border, 20px icon. Folder uses `accentTint`/`accent`; image uses ok tint/`ok`; text/archive/file use `surface`/`inkSecondary`.
- **Emblem / brand mark:** square with bottom-right cut corner: clip polygon `0 0, 100% 0, 100% 72%, 72% 100%, 0 100%`; radius equivalent 5–7; `accent` fill, `onAccent` R in Barlow Condensed 700; 3px rivet dot at top-right. Sizes 26, 28, 46.
- **FAB:** height 56, padding 0 20 0 16, radius 15 with 13px bottom-right cut corner, `accent`/`onAccent`, icon 22, gap 9. Android only, only on a populated Files list.
- **Buttons:** primary 54/48 height, Android pill radius 26, iOS 13; secondary 1px `ruleStrong` outline; tonal = `accentTint` + `accent`; text = `inkSecondary` (danger = `danger`). Disabled opacity 0.40–0.42.
- **Fields:** 54 height connect, 48 search, 44 lookup; radius 10 Android / 11 iOS; `surface` fill, 1px `rule`, focus ring 3px `accentTint` + `accent` border.
- **Sheets:** top radius 28 Android / 16 iOS; drag handle 32–36 × 4; 1px top `rule`; horizontal padding 20. iOS adds a separate Cancel row; Android dismisses by scrim/handle/system Back.
- **Dialogs:** radius 24 Android / 14 iOS; title Barlow Condensed 29 Android / SF 18 semibold iOS; actions right-aligned text buttons Android, stacked full-width hairline buttons iOS (confirm first, bold Cancel last).
- **Tabs:** Android underlined `tab-a` 48 height, 3px accent indicator inset 8; iOS segmented control 48 total height (44px segments), `surfaceRaised` track, active `surface` pill radius 7.
- **Elevation:** flat by default; rows use borders only. Floating only: FAB `0 3px 8px rgba(0,0,0,.24), 0 12px 24px rgba(0,0,0,.20)`; sheet `0 -14px 40px rgba(0,0,0,.28)`; dialog `0 22px 50px rgba(0,0,0,.36)`; snackbar `0 10px 28px rgba(0,0,0,.32)`; popup uses `--shadow-1` (`0 2px 6px` + `0 14px 34px`). Never add a border and a wide soft shadow together.
- **Liquid Glass chrome (iOS 26/27):** phone tab bar = 64pt floating capsule, 32pt radius, 16pt side insets, 16pt above home indicator; toolbar tools grouped in one 26pt-radius glass capsule; sheets 16–28pt radius (popover sheets 28); iPad sidebar = 252pt wide, 26pt radius, 10–12pt outer insets; iPad action sheet/popover = 392pt wide, 22pt radius, anchored 24pt from right/bottom. Standard components render the material natively; the prototype only approximates it.
- **Tablet geometry (1170 × 810 reference landscape):** Android navigation rail 92pt wide; iPad glass sidebar 252pt; content gutters 26–28pt; two-pane ledger with 26pt column gap; rows 72pt tall; Connect split `1fr / 440pt` with 56pt gap; media stage capped 920pt (16:9) with 760pt control bar.

---

## 5. Signature component — the Pour Line

A horizontal gauge that makes resumable upload progress feel physical without blocking the task.

- **Track:** 6px (compact 5px), radius 2, `surfaceSunken`.
- **Fill:** inset 1px top/bottom, `accent`, radius 2; width transitions 450ms linear.
- **Meniscus:** 2px wide × track + 6px tall at the fill's right edge, `pourMeniscus`, 1px `accent` ring. Only while uploading.
- **Ticks:** 1px `ruleStrong` at 25 / 50 / 75%, 2px above and below track; z-order above fill.
- **Uploading:** `accent → pourHeat` horizontal sweep, background-size 240%, 2.4s linear infinite, `prefers-reduced-motion` removes it. Label always states "Uploading" + tabular percentage; color is never the only signal.
- **Failed:** `danger` fill, no meniscus, no sweep; state label "Failed · saved at chunk boundary"; error copy below.
- **Completed:** reaching 100% removes the task from the queue immediately (matching `UploadManager.pruneCompleted()`) and shows an `Upload complete · <name>` snackbar. There is no persistent Finished row, `CAST` stamp, or Dismiss action; `UploadManager` has no dismiss API.
- **Where it lives:** compact ticker on Files (only when uploads are active and the list/search has results, never in loading/offline/error/empty states); full rows on Transfers under a two-cell "Uploading / Needs attention" ledger.
- **Native build:** Compose `Box`/`Canvas` with animated `fillMaxWidth(fraction)` or `Animatable`; SwiftUI `GeometryReader` + `Capsule` with `TimelineView`/repeatForever animation; both reduce to static fill under Reduce Motion / Remove animations.

---

## 6. Iconography

- **Prototype set:** authored 24px stroke icons, 1.8 stroke, round caps/joins. Sizes: 22 default, 18 small, 15 xs, 26 large. Always paired with a text label or `aria-label`.
- **Android handoff:** Material Symbols Rounded, weight 400, fill 0, optical size 24. **iOS handoff:** SF Symbols, regular/medium weight, hierarchical rendering.
- Key mappings:

| Meaning | Prototype | Android | iOS |
|---|---|---|---|
| Files | folder | folder | folder |
| Library | bookmark | bookmark | bookmark |
| Transfers | arrows | swap_vert | arrow.up.arrow.down |
| Search | search | search | magnifyingglass |
| Overflow (Android) | more-v | more_vert | — |
| Overflow (iOS) | ellipsis-circle | more_horiz | ellipsis.circle |
| Upload | upload | upload | arrow.up.to.line |
| Download | download | download | arrow.down.to.line |
| File actions (iOS) | more-h | more_horiz | ellipsis |
| Text file | file-text | description | doc.text |
| Image | image | image | photo |
| Archive | archive | inventory_2 | archivebox |
| History / versions | history | history | clock.arrow.circlepath |
| Restore | restore | restore | arrow.counterclockwise |
| Trash | trash | delete | trash |
| Favourite | star / star-fill | star / star (filled) | star / star.fill |
| Offline | wifi-off | wifi_off | wifi.slash |
| Refresh | refresh | refresh | arrow.clockwise |
| Lock / security | lock | lock | lock.fill |
| Server | server | dns | server.rack |
| Disconnect server | unlink | link_off | rectangle.portrait.and.arrow.right |
| New folder | folder-plus | create_new_folder | folder.badge.plus |
| Rename | pencil | edit | pencil |
| Download ZIP | zip | folder_zip | doc.zipper |
| Extract here | archive | folder_zip / unarchive | archivebox |
| Play / Pause | play / pause | play_arrow / pause | play.fill / pause.fill |
| Skip −10s / +10s | skip-back / skip-fwd | replay_10 / forward_10 | gobackward.10 / goforward.10 |
| Video file | video | movie | film |
| Audio file / player | music | audio_file / music_note | music.note |
| Media HLS tag | text | hls | — (system AVPlayer badge) |
| Delete forever / Trash | trash | delete | trash |

---

## 7. Components by screen

### Connect
- Brand row (46px emblem + RUSTYFILE wordmark), title 52/0.94 max 8ch, lead 15.5/1.48 max 31ch.
- Fields: Server URL (server icon), API Token (lock icon, hidden by default, 44px eye toggle). Both required; primary button disabled until both non-empty.
- Inline help line with underlined `Settings → API Tokens` link opening the "Create an API token" sheet (3 numbered steps + Got it).
- Error banner: `alert-circle`, title "Couldn't reach that server.", recovery "Check the address and that RustyFile is running, then try again."
- Connecting: spinner + "Checking server…"; success lands on Files root with snackbar `Connected to files.ironworks.dev`.
- Security note: Android "Token encrypted with Android Keystore once verified." / iOS "Token stored in the iOS Keychain once verified. Nothing is saved while the check fails."
- Tablet: two-column layout — brand/title/lead left, form + security note in a 440pt column right. The form panel is a solid Foundry surface on every platform; glass belongs to system chrome only (no glass Connect panel on iPad).

### Files
- Android: top app bar (26px emblem on phone, "Files" 31–36 condensed, **New folder** `folder-plus`, overflow `more-v`). iOS: large title "Files"; toolbar tools in one glass capsule on 26/27 — `+` Upload, `folder-plus` New folder, ellipsis-circle overflow. iOS 16–25: standard toolbar buttons.
- Breadcrumb rail DM Mono, ≥44px touch targets, current segment `accent`; horizontal scroll, no wrap.
- Search field 48px, placeholder "Search files and folders"; typing debounces (existing 300ms state holder) and switches body to results; clear button 44px. Stays solid content-layer on every platform.
- Ticker (see Pour Line), then `FOLDERS · n` and `FILES · n` ledger groups. Rows: type tile (folder, text, image, video, audio, archive, file), basename, `Folder · modified` for folders or `size · modified` for files (the API/DTO carries no child count), optional favourite pip; folder chevron; kebab/ellipsis menu 44–48px.
- FAB "Upload" (extended, Android only) is shown only on a full, populated list. Hidden while searching, paginated (`Load more`), loading, offline, error, empty folder, or when a sheet is open. iOS toolbar `+` is always present on Files.
- Row tap: folder opens; text opens Editor; image opens Image viewer; video/audio opens Media player; other files (including archives) download with snackbar "Downloading…" then "Saved … to Downloads".
- States: **Load more** (2 folders + 3 files + plain `Load more` footer; FAB hidden; the cursor API exposes no remaining count), loading skeleton (6 phone / 8 tablet rows), empty folder (single Upload a file CTA, no FAB/ticker), offline cached (banner + cached ledger, Retry), error (Try again only — cached data already appears automatically as the offline banner over the ledger, so there is no no-op "Open cached files" button).
- Overflow: Android popup menu (Refresh folder, Disconnect server) vs iOS floating glass action sheet (New folder, Refresh folder, Disconnect server, Cancel).
- Tablet: Android navigation rail (92pt) or iPad glass sidebar (252pt) replaces the phone tab bar. Files restructures into a two-column ledger: Folders pane left, Files pane right (26pt gap, 72pt rows); with no folders, Files spans the width. Compact Split View width drops back to the single-column phone layout.

### Search
- Results header `RESULTS · n` / `FOR “query”`, rows identical to Files but metadata is `size · path`; matches highlighted with `accentTint` background and `accent` text.
- Searching: spinner + "Searching for “query”…" + 4 skeleton rows.
- No matches: search icon tile, "No matches for “query”", guidance, Clear search button.
- Tablet: results grid becomes two columns with 26pt gap; header spans both columns. Same rows and actions.

### File actions sheet
- Header: 42px type tile, name, path (DM Mono), meta `size · type · modified`.
- Actions are capability-driven and ordered:
  1. **Primary open:** Open folder / Open in editor / Preview image / Play video / Play audio (absent for binaries and archives).
  2. **Transfer/archive:** Download ZIP (folders); Download (files); Extract here (`.zip`, `.tar.gz`, `.tgz` only — server-side unpack next to the archive).
  3. **Organize:** Rename.
  4. **Library:** Add/Remove favourite; Version history (files only).
  5. **Destructive:** separator, then Move to Trash (danger colour, sublabel "Restorable from Library → Trash").
- Each row: 38px icon plate + label + optional DM Mono sublabel. Android bottom sheet 28dp top corners; iOS standard/glass sheet with Cancel row. iPad regular width = native row-anchored 392pt glass popover (the HTML mock approximates this with a right-edge 392px panel); Android tablet = 392dp right-anchored panel. The ledger stays visible behind the scrim.
- **New folder / Rename dialog:** platform alert dialog with one 48px text field (placeholder "Folder name" / prefilled file or folder name); confirm disabled when blank; inline error for `/` or duplicate names; Enter confirms. **Move to Trash dialog:** "Move to trash?" naming the path and Library → Trash; confirm "Move to trash" in danger.
- **Mutation feedback is non-optimistic:** create, rename, move-to-trash and extract show no success toast/snackbar on either platform. The refreshed Files ledger is the confirmation; failures surface in the Files error/offline banner. Downloads, editor saves/reload, and Library actions (Trash restore, Delete forever, version restore, remove favourite from Favourites) show transient confirmations on Android and iOS. Toggling a favourite from Files/Image/Recent changes the star/pip state without an optimistic toast.

### Editor
- Detail bar: back, filename + path, Save. Save disabled while clean, saving, or in conflict. Android tonal pill; iOS 26/27 glass back circle + tinted glass Save capsule; iOS 16–25 plain trailing Save text button.
- Code surface: line-number gutter 42px, DM Mono 13/21, markdown/TOML syntax palette, textarea overlay with rust caret and themed selection. Hardware Tab inserts two spaces at the selection (implemented in both the Compose BasicTextField key handler and the iOS UIKit editor). Status strip: `SAVED/UNSAVED/SAVING/CONFLICT · n LINES` with coloured dot + `UTF-8 · LF`.
- Conflict (HTTP 412): inline error banner "File changed on the server. Reopen it to load the latest version before saving." + Reload action; Save disabled. Reload restores latest content and snackbar.
- Back with unsaved changes: confirm dialog "Discard changes?" Cancel/Discard.
- Saving: spinner in Save button; completion snackbar `Saved <name>`.
- Tablet: full-width code surface, wider gutters; no sidebar so the editing surface keeps maximum width.

### Image viewer
- Always dark matte `#0C0B0A` in both themes. Top bar: back, filename centred, favourite star, download. Image `object-fit: contain`, full width. Favourite toggles the pressed star state immediately; no toast is required.
- Bottom meta bar: filename + `JPEG · 1600 × 1100 · 199 KB` in DM Mono.
- States: loading spinner + "Loading image"; error state "Couldn't load this image" + Try again.
- iOS 26/27: top controls are dark clear-glass circles and metadata sits in a floating dark glass bar (dimming layer behind); solid dark controls on iOS 16–25.

### Media player (new)
- Always dark matte `#0C0B0A`, same immersive family as Image viewer. Top bar: back (glass on iOS 26/27), filename centred, stream tag `HLS` or `AUDIO`, Download.
- Video: 16:10 poster frame on phone (16:9 capped 920px on tablet) using the sample photo as poster in the mock; dark veil; centred 66px play/pause glass button. Audio: centred 112px rust music glyph on a glass plate, large condensed track name, `MP3 · 44.1 kHz · Stereo · 4.8 MB` DM Mono line.
- Transport bar: floating 22px-radius dark glass panel; filename + `HLS · 1080p` / `Audio · 128 kbps`; current time, 6px rust fill track with 12px knob and duration; ±10s buttons + 52px rust play/pause circle. Tap/click track scrubs; Left/Right arrows seek 5s in the prototype.
- Loading: "Preparing playback" + signed HLS/media URL copy. Error: "Couldn't start playback" + Try again.
- Native mapping: Android ExoPlayer (`PlayerView`, `HlsMediaSource` for video, `ProgressiveMediaSource` for audio); iOS `AVPlayerViewController`/`AVPlayer` (system glass controls on 26/27, Picture-in-Picture, background audio already declared). Real playback is simulated in HTML.

### Transfers
- Two-cell ledger summary strip: Uploading (accent) and Needs attention (danger when > 0) — counts in Barlow Condensed 30, labels DM Mono 11 uppercase.
- Sections: Uploading, Needs attention. Each row: type tile, filename, tabular percentage, destination + `uploaded of total`, Pour Line, state line.
- Uploading state line: `upload_icon Uploading · resumable in 8 MB chunks`.
- Failed: `Failed · saved at chunk boundary`, full error copy (never truncated to one line), Retry (tonal Android / text iOS) and Remove.
- Completed: reaching 100% prunes the task from the queue and confirms with an `Upload complete · <name>` snackbar. No persistent Finished section, `CAST` stamp or Dismiss action — `UploadManager` has no dismiss API.
- Empty: "Queue is clear" + Browse files.
- Transfers badge on bottom nav/rail/sidebar = uploading + failed, hidden when queue is empty. `PAUSED`/`CANCELED` are not surfaced because current `UploadManager` never produces them.
- Tablet: summary strip spans content width; ledger capped to an 840–860px column below it.

### Library
- Tabs: Favourites / Recent / Trash / Versions.
- **Stats strip** (all tabs): three-cell ledger row — `FILES 128 · 4.6 GB`, `TRASH n items · 164 MB`, `VERSIONS 34 · 612 MB` — DM Mono 11 labels + 13–14.5 DM Mono values on `surface` with 1px rules. Trash count reflects the live trash list; other values are synthetic server stats. No cards, no icons.
- Favourites: Pinned · n, rows with favourite basename, parent path (or "In root"), trailing filled star remove button; empty state "Nothing pinned yet".
- Recent: `kind · timestamp` meta, trailing star toggle; empty state "No recent activity"; deleted/renamed paths stay consistent in the mock data.
- Trash: non-clickable rows with basename, original path, `size/Folder · Deleted <when>` on two meta lines; trailing Restore and Delete-forever icon buttons (44–48px, delete in danger); Delete confirms "Delete forever?" and shows `Deleted <name> forever`; Restore returns the item to its original parent and shows `Restored <name>`; empty state "Trash is empty".
- Versions: lookup row with path field + Load. Remember last loaded path when returning to the tab. Rows: `v{n}` condensed 25, size + `CURRENT` tag (newest = highest version number; DTO has no current flag), timestamp, Restore button (not on current). Restore confirms "Restore this version?" and shows `Restored version v{n}`. Empty states: guided "See what changed" when no path; "No earlier versions" when path has none.
- File actions sheet "Version history" jumps directly to Library → Versions with the path loaded.
- Success feedback parity: Favourites removal shows `Removed <name> from favourites`; Recent toggles its star with no toast; Trash restore/delete, version restore and Favourites removal show snackbars on both Android and iOS. Library refresh itself has no success toast.
- Tablet: same content measure (max 820–840px centered); stats strip stretches to content width; iOS segmented tabs sit on glass on 26/27.

## 8. Motion

| Moment | Duration / curve |
|---|---|
| Press feedback (icon buttons, rows, FAB, buttons) | 120ms `cubic-bezier(.2,.8,.2,1)`, scale .93–.98 or surface tint |
| Hover / focus tint | 140–160ms ease-out |
| Screen enter (navigation only; never while overlays are open) | 240ms `cubic-bezier(.2,.8,.2,1)`, opacity 0→1 + translateY 6→0 |
| Bottom sheet | 320ms `cubic-bezier(.2,.85,.25,1)` up; scrim fade 200ms |
| Dialog / popover | 200ms `cubic-bezier(.2,.85,.25,1)` fade + 8px rise + .985→1 scale |
| Snackbar | 250ms rise-in; auto-dismiss 3600ms |
| Bottom-nav indicator / glass active pill | 180ms background/tint |
| Android tab indicator | 180ms |
| Pour Line fill width | 450ms linear |
| Pour Line heat sweep | 2.4s linear infinite, only while uploading |
| Media timeline tick (mock) | 500ms interval, 450ms linear fill transition |

- **One authored brand moment:** the Pour Line. Everything else is quiet platform feedback.
- **iOS 26/27 Liquid Glass motion belongs to the system:** tab-bar minimize on scroll, sidebar/tab-bar adaptation, anchored menu/popover presentation, sheet spring, and AVPlayer transitions come from native SwiftUI/UIKit. Do not rebuild them with custom animations. On iOS 16–25 use standard navigation/sheet transitions.
- **Reduced motion:** web `prefers-reduced-motion: reduce`, Android Remove animations, iOS Reduce Motion disable scripted transforms/animations; skeletons become static 75% opacity; Pour Line stays static; media controls remain usable; use crossfades for screen changes.
- **Haptics in production:** light impact on favourite toggle, upload start/complete, play/pause; warning/error notification on failed upload. Not shown visually.

---

## 9. Adaptive contract

| Area | Android (Material 3) | iOS (HIG / SwiftUI) |
|---|---|---|
| Minimum OS | minSdk 26 | **iOS 16.0**; build with iOS 27 SDK |
| Phone shell | Bottom navigation bar (3 destinations, active pill indicator); top app bar | Floating Liquid Glass tab bar on iOS 26/27 (content scrolls behind, 118pt bottom inset), standard tab bar on iOS 16–25; large title collapsing to inline |
| Tablet shell | Navigation rail (92dp, 3 destinations) on expanded width; phone bottom bar below breakpoint | `TabView` with `sidebarAdaptable`: floating Liquid Glass sidebar (252pt) in regular width on 26/27; standard sidebar/tab chrome on 16–25; phone tab bar in compact width |
| Content layout on tablet | Two-pane folders/files ledger, two-column search results, max 840px Library/Transfers column, two-column Connect | Same structural rules: two-pane ledger, two-column search, 840px readable lists, two-column Connect, 920px media stage, 760px media controls |
| Files primary actions | Extended FAB Upload (only on full list); top bar New folder + overflow | Toolbar glass group: `+` Upload, `folder-plus` New folder, ellipsis-circle overflow; no FAB |
| Action sheet / menus | Material bottom sheet (28dp top corners) on phone; 392dp right-anchored panel on tablet; dropdown popup for overflow | Glass sheet with separate Cancel row on phone (26/27); native row-anchored 392pt glass popover on iPad (HTML mock approximates with a right-edge panel); floating glass action sheet for overflow; solid system sheet on 16–25 |
| Library tabs | Underlined Material tabs, 48dp | Glass segmented control on 26/27, system segmented control on 16–25; 44pt segments |
| Dialogs | 24dp radius, right-aligned text buttons; text field for New folder/Rename | 14pt radius glass alert on 26/27, solid system alert on 16–25; stacked hairline buttons; text field in alert |
| Fonts | Barlow UI + Barlow Condensed display + DM Mono data, in sp | SF Pro for controls/body, Barlow Condensed for brand display moments, DM Mono data; Dynamic Type styles |
| Search | Solid 48dp content-layer field, ImeAction.Search | Solid search field (or native search tab later) with submitLabel(.search); never glassed in this system |
| Media playback | ExoPlayer `PlayerView`: HLS for video, progressive for audio; system transport controls | `AVPlayerViewController`/`AVPlayer`: system Liquid Glass controls on 26/27, Picture-in-Picture, rotation, background audio; solid chrome fallback on 16–25 |
| Liquid Glass scope | n/a | **System chrome only:** tab bar, sidebar, toolbar buttons/groups, sheets, menus, alerts, segmented control, system media controls, dark glass controls over image/media. Foundry content stays solid. |
| Liquid Glass appearance | n/a | Support Tinted → Clear range of iOS 27; Clear only legible with dimming layer over media; preview both tones in HTML. No hand-rolled glass on content. |
| Back | System Back / predictive Back; breadcrumbs also navigate | Navigation stack back + edge-swipe back; editor guards only dirty state; sheets/popovers dismiss natively |
| Touch & pointer | 48 × 48 dp minimum; hover/focus for pointer/trackpad on tablets | 44 × 44 pt minimum; pointer hover + keyboard focus on iPad; hardware keyboard shortcuts (e.g. ⌘S save, ⌘F search) as a follow-up |
| Insets / windows | Edge-to-edge status/nav/cutout/IME; window size classes drive rail vs bottom bar; multi-window and foldables | Safe area, Dynamic Island, home indicator; size classes drive sidebar vs tab bar; Split View / Slide Over / Stage Manager widths; all iPad orientations already allowed |
| Colour | Static Foundry `ColorScheme` light/dark; Dynamic Color off by default to preserve rust | Semantic colour sets (Any/Dark) in asset catalog; one tint `accent`; system materials/Liquid Glass for chrome |
| Haptics | `HapticFeedbackType` light / reject | `UIImpactFeedbackGenerator(.light)` / `UINotificationFeedbackGenerator(.warning)` |

Non-negotiables: system back works everywhere; iOS edge-swipe back stays alive; no iOS controls on Android; no Android FAB/snackbar pattern on iOS; no bottom tab bar on detail screens (Editor, Image, Media, Connect); no stretched phone layout on tablets; no glass on content rows/cards.

---

## 10. Accessibility

- All text pairs listed in §2 pass AA; state colours are paired with icon + text. Glass chrome must be tested on Tinted and Clear tones over the brightest and darkest content; text/icons keep AA (or use a stronger tint/scrim).
- iOS: support Reduce Transparency (material becomes opaque), Increase Contrast (stronger borders/tints), Reduce Motion and Dynamic Type; test XL/XXXL on long filenames and titles. Android: font scale 1.3×, high-contrast/tonal contrast, Remove animations.
- Every icon-only button has an accessible name. Verified in the HTML prototype across 2 platforms × 2 device classes × 8 interactive screens: 0 unnamed buttons, 0 visible buttons under 44px.
- `aria-current` on active navigation (bottom bar, rail, sidebar); `role="progressbar"` with aria values on Pour Line; `role="slider"` with aria values on media scrubber; `role="alert"` on errors and dialog field errors; `role="status"` on snackbars/banners; `role="dialog"`/`role="alertdialog"` with `aria-modal`.
- Keyboard: visible focus rings; Escape closes sheet/popup/dialog; Enter/Space activates ledger rows; Enter confirms New folder/Rename; hardware Tab inserts two spaces at the selection in the editor (Compose `onPreviewKeyEvent` handler implemented; iOS UIKit editor handles Tab); Left/Right seeks media when the track is focused.
- Form validation is inline and persistent (never colour-only): duplicate names and `/` in names explain the fix; confirm is disabled until a value exists.

---

## 11. Content voice

- Buttons name the outcome: "Connect", "Upload a file", "New folder", "Create folder", "Rename", "Download ZIP", "Extract here", "Move to trash", "Delete forever", "Restore", "Try again", "Reload", "Retry", "Remove".
- Headlines state the situation plainly; body copy names the recovery. Examples: "Couldn't load this folder" → check connection/server, then Try again (cached data appears automatically as the offline banner over the ledger); "Couldn't start playback" → signed media URL failed, Try again; "File changed on the server." → Reload before saving.
- Mutation feedback is non-optimistic: create/rename/move-to-trash/extract rely on the refreshed ledger; failures show the Files banner. Completed uploads leave the queue and confirm with a snackbar; there is no fake Finished history or Dismiss action.
- Never truncate a failure reason. Failed uploads show the full error and state that progress is saved.
- Technical strings appear only in metadata and code (paths, sizes, HLS, 8 MB chunks, ETag/412 explained in plain language). Stream labels ("HLS", "Audio") are short spec tags, paired with full filenames.
- Destructive language is explicit: "Move to Trash" is restorable; "Delete forever" is permanent; both confirm first.
- No "Oops!", no exclamation marks, no shaming copy.

---

## 12. Provenance and assets

| Asset | Provenance | Status |
|---|---|---|
| Fonts `design/mock/fonts/*.woff2` | Barlow & Barlow Condensed (Jeremy Tribby), DM Mono (Colophon Foundry) via Google Fonts, SIL Open Font License | Mock-only files; bundle equivalent TTFs/OTFs with licence file in app handoff |
| Emblem "R" mark | Original proposal for this prototype (clipped square + rivet) | Needs user approval; existing launcher foreground is generic. Plan Icon Composer layered icon for iOS 26/27 |
| Icons | Authored inline SVG symbols in `design/mock/index.html` | Map to Material Symbols / SF Symbols in handoff (no custom icon font) |
| `design/mock/assets/sample-photo.jpg` | Lorem Picsum photo ID 1067 (Unsplash-sourced sample), 1600 × 1100 | Placeholder for Image viewer and the simulated video poster; replace with user imagery in production |
| File tree, names, sizes, timestamps, server URL, token, upload queue, versions, stats (128 files · 4.6 GB, etc.), trash entries | Synthetic demo data written for this mock | Never present as real server data |
| Media playback in HTML | Simulated timeline, poster image, no bundled audio/video stream | Native ExoPlayer/AVPlayer is the real implementation |

Review screenshots are generated locally from the HTML prototype for QA and are **not committed** (`design/shots/` and `.impeccable/` are ignored working artifacts). The reproducible source of truth is `design/mock/index.html`.

---

## 13. Handoff map (approved and ported in two UI-only sessions)

Status: the Android port is implemented under `androidApp/**` (BUILD SUCCESSFUL, 44 shared tests pass, emulator smoke checks done); the iOS port is authored under `iosApp/**` (static syntax/project checks only — Xcode 27/macOS build and Simulator verification still required). Shared KMP/backend code is unchanged. The map below records the implementation contract for review and follow-up sessions.

**Post-approval polish and spec alignment (applied after the first port feedback):**
- Mock + docs aligned to real API/upload behavior: `Folder · modified` rows (no child count), plain `Load more` (no remaining count), active/failed-only Transfers with a two-cell summary and prune-on-complete + completion snackbar (no persistent Finished/Dismiss history), `Try again`-only error state (no no-op cached-files button), solid Foundry Connect form panel on iPad, row-anchored native iPad popover described accurately, and non-optimistic create/rename/move-to-trash/extract/favourite feedback.
- Android editor: hardware Tab now inserts two spaces at the selection/range via `TextFieldValue` + `onPreviewKeyEvent` in `ViewerScreens.kt`; `:androidApp:assembleDebug` passes.
- iOS: `FoundryAppearance` now re-applies Barlow Condensed scaled large-title attributes on `UIContentSizeCategory.didChangeNotification` and refreshes existing navigation bars without touching their system background/Liquid Glass configuration. Library feedback parity added: `Deleted <name> forever`, `Restored version v{n}`, `Removed <name> from favourites` (Favourites remove only). Still uncompiled pending Xcode 27/macOS.
- **Follow-up cleanup for the next native UI pass:** both native ports still carry the initial mock's transient/UI-local Finished section + Dismiss action in Transfers (shared `UploadManager` prunes completed tasks, so it is usually unreachable); remove that UI to match this updated spec. iOS also still needs the Xcode 27 compile/Simulator pass, app icon artwork, and a non-optimistic error-state copy check.

### Compose (Android phone + tablet)
- **Theme/tokens:** replace `ui/theme/Theme.kt` with Foundry light/dark `ColorScheme`, `FoundryTypography` (sp) and `FoundryShapes`; disable Dynamic Color by default. Add font resources under `res/font/`.
- **Shell:** `MainActivity.kt` — root shell with `Files | Library | Transfers` plus detail routes (`Editor`, `Image`, `Media`) above it. Use `WindowSizeClass`: compact = bottom navigation bar; expanded/medium = `NavigationRail` (92dp) + content. Disconnect moves to Files overflow → confirm dialog.
- **Files:** `BrowseScreen.kt` — replace the six-button toolbar (UP, REFRESH, UPLOAD, NEW DIR, LIBRARY, DISCONNECT) with top app bar (title, New folder, overflow), breadcrumb rail, 48dp search, ticker, ledger rows or two-pane tablet layout, extended FAB only on a full populated list, Load more footer. Action sheet must include Open/Download/Download ZIP/Extract here/Rename/Favourite/Version history/Move to Trash with capability gating. Add New folder/Rename form dialog and Move to Trash confirm dialog. Keep `BrowseStateHolder` calls (`createDirectory`, `rename`, `delete`, `extractArchive`) unchanged; add `downloadArchive`/`download` in ViewModel.
- **Editor/Image/Media:** `ViewerScreens.kt` — Foundry editor surface (line numbers, syntax palette, Save only when dirty, conflict banner + Reload, discard guard, status strip). Dark matte Image viewer with metadata. Media player using ExoPlayer `PlayerView` + `HlsMediaSource` for video and `ProgressiveMediaSource` for audio (already partly present at `MediaScreen`/`MediaPlayer`); style the top bar and keep system transport controls. Respect Reduced Motion.
- **Transfers:** new `ui/transfers/TransfersScreen.kt` with two-cell Uploading / Needs attention summary strip, Pour Line rows, full error copy, Retry/Remove; completed uploads prune from the queue and confirm via snackbar; ticker on Files; badge hidden on empty queue. Keep `UploadManager` / `UploadWorker` behaviour; do not add pause or a persistent Finished/Dismiss history.
- **Library:** `LibraryScreen.kt` — new top-level destination; title tabs; 3-cell stats strip from `LibraryUiState.stats`; Foundry rows; Trash Restore + danger Delete with `AlertDialog` before `purgeTrash`; Versions prefill from file actions + confirm restore; empty states. Keep `LibraryStateHolder` signatures.
- **Connect:** `LoginScreen.kt` — brand row, condensed title, fields, help sheet, loading/error, Keystore note; tablet two-column layout.
- **Shared components:** `ui/components/FoundryComponents.kt` — TypeTile, LedgerRow, PourLine, UploadTicker, Banner, EmptyState, FoundryDialog, ActionSheet, Snackbar host. Icons: Material Symbols Rounded per §6.

### SwiftUI (iPhone + iPad; iOS 16 minimum, built with iOS 27 SDK)
- **Deployment:** keep `IPHONEOS_DEPLOYMENT_TARGET = 16.0`; gate Liquid Glass-specific APIs / behaviours with `#available(iOS 26.0, *)` (or the current SDK's availability) and keep standard system components on iOS 16–25. Building with the iOS 27 SDK lets native controls adopt Liquid Glass automatically.
- **Shell/navigation:** `ContentView.swift` — replace the pushed Library with `TabView(selection:)` (Files, Library, Transfers), each in a `NavigationStack`. Use `.tabViewStyle(.sidebarAdaptable)` for iPhone tab bar ↔ iPad sidebar; apply `.tabBarMinimizeBehavior(.onScrollDown)` on iOS 26+. Do not draw custom bar backgrounds; let the system tab bar/sidebar/toolbar glass and scroll edge effects work. iPad may use `NavigationSplitView` or the adapted sidebar; ensure compact Split View returns to the phone tab structure.
- **Toolbars & sheets:** Files toolbar group: Upload (+), New folder, overflow ellipsis. Use native `.sheet`, `.confirmationDialog`, `.alert`, `.popover` on iPad regular width for file actions; use `.presentationDetents`, `.presentationDragIndicator` on phone. No custom glass views on rows/cards. Keep `fileImporter` multi-select, full-screen covers for Image/Media, sheet for Editor.
- **Files actions:** extend `EntryActionMenu` and `BrowseViewModel` prompts for Rename/New folder/Delete; wire `downloadArchive`, `extractArchive`; add Load more footer; build two-pane tablet Files layout (Folders + Files) with size-class switching. Keep `BrowseStateHolder` methods.
- **Media:** replace the hand-built `MediaPlayerView` with `AVPlayerViewController` via `UIViewControllerRepresentable` (system Liquid Glass controls on 26/27, PiP, rotation, background audio); keep loading/error states and signed URL/HLS resolution in the ViewModel. Image preview: dark matte, glass controls on 26/27, metadata bar.
- **Editor:** inline nav title, trailing Save disabled when clean/saving/conflict; monospaced DM Mono editor with line-number gutter; 412 banner + Reload; discard guard.
- **Library:** segmented picker + stats strip + Favourites/Recent/Trash/Versions rows; Trash uses native alerts for permanent delete; Versions prefill + confirm restore; stats from `SystemStatsDto`.
- **Theme/assets:** add `Theme.swift` + components + semantic colour sets in `Assets.xcassets` (Any/Dark). Use SF Symbols per §6. Use `UIFontMetrics` for Barlow display and system text styles for controls. Use Icon Composer layered app icon (26/27) with a flat fallback.
- **Motion/accessibility:** system transitions only for glass chrome; respect Reduce Motion, Reduce Transparency, Increase Contrast, Dynamic Type; test Tinted and Clear glass appearances.

### Verification gates after implementation
- **Android:** `.gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug`; emulator screenshots phone + tablet, light + dark, portrait + landscape, font scale 1.3×; verify navigation rail, two-pane Files, dialogs, media (ExoPlayer), archive/file actions, stats.
- **iOS (on macOS/Xcode 27):** build, run on iPhone and iPad simulators, both orientations, Split View widths, light + dark, Tinted + Clear glass, Reduce Transparency, Increase Contrast, Reduce Motion, large Dynamic Type; verify tab bar ↔ sidebar adaptation, glass toolbar/sheets/popovers, AVPlayerViewController/PiP, background audio, edge-swipe back.
- **Both:** re-check contrast, 48dp/44pt targets, full error text, and every state covered in `design/mock/index.html`.
