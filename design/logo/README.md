# RustyFile Mobile — Cast Plate Logo Kit

Final identity kit for **RustyFile Mobile**, selected from the three logo directions on 2026-12-16.

## Design rationale

**Cast Plate** extends the Foundry brand system's existing clipped-square plate into an ownable app mark. A custom heavy **R** is punched out of the plate in negative space; the R's 45° sheared leg echoes the plate's cut corner and the 45° geometry of the Foundry Pour Line. A single circular **rivet punch** in the top-right corner ties the mark to the workshop/foundry idea while doubling as an icon detail. The palette stays inside Foundry: oxidized Rust `#B8431C` on Bone `#F7F4EE`/Ground `#EFEAE1`, Ink `#1B1916` for the Barlow Condensed Bold wordmark, and Bright Rust `#F27545` on dark grounds.

The negative-space cut-out keeps the mark legible in one colour, reversed, and as an app icon. The 16 px favicon/web icons use a simplified small-size cut that drops the rivet hole; the primary app icon keeps the rivet.

## Folder map

| Path | Contents |
|---|---|
| `masters/` | Editable vector masters: `rustyfiles-symbol.svg`, `rustyfiles-symbol-small.svg`, `rustyfiles-wordmark.svg` (outlined Barlow Condensed Bold), `rustyfiles-logo-horizontal.svg`, `rustyfiles-logo-stacked.svg` |
| `logo/` | Usage variants: rust/ink colour, ink, white, bone/reversed, bright rust dark-ground, mono rust, small cut, wordmark-only, horizontal and stacked lockups; `logo/png/` high-res transparent PNGs |
| `app-icons/` | Primary app icon (full-bleed and rounded preview, 1024/512/180 PNGs incl. rivet), iOS dark/tinted 1024 PNGs + sources, maskable icon, Android adaptive foreground + monochrome XML + preview, splash lockup source |
| `exports/` | `export_variants.py` output from the symbol master: black/white/mono/square symbols, small-cut app-icon variants, favicon/web/PWA icon set and manifest |
| `presentation/` | Final presentation board: `rustyfiles-logo-board.html` + 5 PNG slides in `slides/` + `spec.json` |
| `guidelines/` | `rustyfiles-logo-guidelines.md` — clear space, sizes, colour, typography, app icons, misuse |

## How to use

- Light grounds (Bone/Ground/white): `logo/rustyfiles-logo-horizontal-color.svg` or `logo/rustyfiles-symbol-color.svg`.
- Dark grounds: `logo/rustyfiles-logo-horizontal-reversed.svg` (Bone on Ink/Rust) or `logo/rustyfiles-logo-horizontal-color-dark.svg` (Bright Rust + Charcoal on near-black).
- App icon: `app-icons/rustyfiles-app-icon.svg` / `app-icons/rustyfiles-app-icon-1024.png` (Rust tile, Bone plate, rivet included).
- Favicon/web: `exports/favicon.ico`, `exports/favicon.svg`, `exports/icon-512.png` etc. (small cut without rivet).
- Social/avatar/square: `exports/rustyfiles-square.svg` or `app-icons/rustyfiles-app-icon-rounded.svg`.

All supplied SVGs are vector-only with live `<text>` removed (wordmark is outlined paths), no rasters, no filters, and colours on the elements.

## Verification & handover

- **SVG Audit:** symbol master, app icon and color lockups pass structural checks. Symbol and app icon score **100/100**; lockups carry the expected `near-miss-angle` advisory on four Barlow Condensed glyph edges (74.4°/72.7°/75.5°/104.5°) and complexity for outlined type — these are intentional licensed font outlines, not hand-snapped symbol geometry. Wordmark-only lockup is extra-wide by design; use the stacked lockup or symbol below 160 px.
- **Scale tests:** symbol checked at 16 / 24 / 32 / 64 px; 64/32/16 concept sheet rendered; small-size cut removes the rivet below 24 px. Lockups checked at display scale; board mockups show app icon, website header, README, terminal, sticker and social profile.
- **One-colour / reversed / greyscale:** tested in black, white, rust mono, reversed Bone-on-dark and Bright-Rust-on-dark. Contrast ratios in guidelines (e.g. Rust/Bone 4.96:1, Bone/Dark 17.02:1, Bright Rust/Dark 6.59:1).
- **Wordmark:** Barlow Condensed Bold (SIL OFL) extracted to vector paths with fontTools; inter-letter tracking 12/1000 em; licence files remain in the app repo. No live text in delivered logo files.
- **No trademark clearance performed:** run a trademark database and reverse-image search before public launch. Pantone/CMYK values are approximate and must be proofed by a printer.
- **Launcher integration:** Android adaptive icon foreground at `androidApp/src/main/res/drawable/ic_launcher_foreground.xml`, background `#B8431C`, and Android 13+ themed `<monochrome>` layer pointing at `drawable/ic_launcher_monochrome.xml`; iOS `AppIcon.appiconset` contains opaque 1024×1024 RGB `AppIcon-1024.png` (light), transparent-canvas `AppIcon-1024-Dark.png`, and opaque grayscale `AppIcon-1024-Tinted.png`, wired through `Contents.json` for iOS 18+ appearances.
- **Splash integration:** Android uses `androidx.core:core-splashscreen` (`Theme.RustyFile.Splash`) + the Foundry Compose splash (`androidApp/.../ui/splash/SplashScreen.kt`, lockup `drawable/ic_splash_lockup.xml`) held until session restore + minimum brand beat; verified on Pixel_9a emulator (system splash mark -> full lockup/caption/Pour Line -> app). iOS `UILaunchScreen` uses `LaunchBackground` + `LaunchLockup` assets (source `app-icons/rustyfiles-splash-lockup.svg`), followed by the matching SwiftUI splash overlay in `ContentView.swift`.
- **Not done yet:** iOS asset-catalog build/simulator verification on macOS/Xcode, store listing screenshots, or a PR/commit.

## Palette summary

| Token | HEX | Role |
|---|---|---|
| Rust | `#B8431C` | Primary plate, app icon background |
| Bright Rust | `#F27545` | Plate/symbol on dark grounds |
| Ink | `#1B1916` | Wordmark, dark text, dark ground |
| Bone | `#F7F4EE` | Reversed plate, app icon plate |
| Ground | `#EFEAE1` | Warm light surface |
| Charcoal | `#F1ECE2` | Reversed wordmark/text |

Fonts: Barlow Condensed Bold (wordmark/display), Barlow (UI/body), DM Mono (data) — SIL Open Font License.
