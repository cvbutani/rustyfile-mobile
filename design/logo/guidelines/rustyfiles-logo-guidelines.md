# RustyFile Mobile — Cast Plate Logo Guidelines

> Compact guidelines for product, engineering and partner use. Keep it simple: use the approved files as supplied, don't redraw the mark.

## 1. The mark

**Idea:** The clipped **Foundry plate** becomes the app badge — a custom **R** punched out in negative space, with one rivet hole punched through the plate.

The R's 45° sheared leg echoes the plate's cut corner and the Pour Line's foundry language. The open counters let the background show through, so the mark works in one colour, reversed and at app-icon size.

**Approved versions**
- **Primary horizontal:** colour symbol + Ink wordmark on Bone/Ground/white.
- **Stacked:** square and narrow formats, social avatars, stickers.
- **Symbol only:** app icon, favicon, avatar.
- **Wordmark only:** where the brand is already established in context.
- **Reversed:** Bone symbol/wordmark on Rust, Ink or dark grounds.
- **Dark-ground colour:** Bright Rust symbol + Charcoal wordmark on near-black.
- **Small-size cut:** favicon/web icon/SVG favicon omits the rivet hole for clarity below 24 px.
- **Masters:** `masters/` are the editable vector sources; `logo/` contains named usage variants; `app-icons/` contains icon artwork.

## 2. Clear space

Define **X = the width of the R's vertical stem** (≈ 14.5% of the plate width; 29 units in the 256 master). Keep at least **1X** clear on all four sides of the symbol, lockup or wordmark. Never crowd the clipped corner or the punch hole; use the full lockup instead of squeezing the symbol.

## 3. Minimum sizes

| Version | Screen | Print |
|---|---:|---:|
| Horizontal lockup | 160 px wide | 35 mm wide |
| Stacked lockup | 96 px wide | 22 mm wide |
| Symbol / avatar (with rivet) | 24 px | 8 mm |
| Favicon / small cut (no rivet) | 16 px | 6 mm |
| Wordmark only | 120 px wide | 25 mm wide |

The primary symbol reads at 24 px; at 16 px use the **small-size cut** (`logo/rustyfiles-symbol-small.svg` / `app-icons/favicon.*`).

## 4. Colour

| Token | HEX | RGB | CMYK (approx.) | Pantone (nearest, proof) |
|---|---|---|---|---:|
| Rust (primary) | `#B8431C` | 184, 67, 28 | 0, 64, 85, 28 | 173 C / 7586 C — proof |
| Bright Rust (dark grounds) | `#F27545` | 242, 117, 69 | 0, 52, 71, 5 | 1635 C — proof |
| Ink (wordmark / dark) | `#1B1916` | 27, 25, 22 | 0, 7, 19, 89 | Black 6 C — proof |
| Bone (reversed mark) | `#F7F4EE` | 247, 244, 238 | 0, 1, 4, 3 | Warm off-white / stock |
| Ground (light surface) | `#EFEAE1` | 239, 234, 225 | 0, 2, 6, 6 | Warm ground / stock |
| Charcoal (reversed text) | `#F1ECE2` | 241, 236, 226 | 0, 2, 6, 5 | — |

CMYK values are approximate conversions; confirm with printer proofs. Pantone matches are starting points, not certified matches.

**Approved logo / background pairs**
- **Rust plate + Ink wordmark** on Bone `#F7F4EE`, Ground `#EFEAE1` or white: Rust on Bone 4.96:1; Ink on Bone 15.98:1. (`logo/rustyfiles-logo-horizontal-color.svg`)
- **Bone plate + Charcoal/Bone wordmark** on Ink `#1B1916` or `#141210`: Bone on `#141210` 17.02:1. (`logo/...-reversed.svg`)
- **Bright Rust plate + Charcoal wordmark** on `#141210`: Bright Rust on dark 6.59:1. (`logo/...-color-dark.svg`)
- **Bone mark on Rust tile** (app icon): Bone on Rust 4.96:1. (`app-icons/rustyfiles-app-icon.svg`)
- **Ink/Black or White one-colour** on high-contrast grounds: use `logo/...-ink.svg`, `...-white.svg`, `exports/rustyfiles-black.svg`, `exports/rustyfiles-white.svg`.
- **Rust mono on light** (`logo/rustyfiles-logo-horizontal-mono-rust.svg`) for single-colour brand applications.

The cut-out R and punch hole must stay **transparent** so the approved background shows through. Never fill them with a second ink.

## 5. Typography

- **Wordmark:** Barlow Condensed Bold, uppercase `RUSTYFILE`, outlined to vector paths in the supplied SVG. Do not retype and reset the wordmark; use the supplied artwork.
- **Display / headlines:** Barlow Condensed SemiBold or Bold.
- **UI / body:** Barlow Regular / Medium / SemiBold.
- **Data, paths, measurements:** DM Mono Regular / Medium.
- **Licences:** Barlow & Barlow Condensed and DM Mono are SIL Open Font License; licence files live in the app repository under `iosApp/iosApp/Fonts/`. Fonts are bundled in the app; web fallback: `system-ui, -apple-system, 'Segoe UI', Arial, sans-serif` (condensed display fallback: `'Arial Narrow', sans-serif`).
- The wordmark paths were generated from the bundled Barlow Condensed Bold font and must not be reconstructed from another typeface.

## 6. App icon and web icons

- **Primary app icon:** `app-icons/rustyfiles-app-icon.svg` — full-bleed Rust `#B8431C` tile with Bone Cast Plate (rivet included); platform applies its own rounded mask. PNGs: `rustyfiles-app-icon-1024.png`, `-512.png`, `-180.png`.
- **Rounded preview:** `app-icons/rustyfiles-app-icon-rounded.svg` (not for iOS full-bleed submissions; for web/PWA preview).
- **Android adaptive:** use `app-icons/android-adaptive-foreground.xml` (Bone vector, 108 dp, 50 dp plate inside the 66 dp safe zone) with a `#B8431C` background layer. Preview: `app-icons/android-adaptive-preview.svg`.
- **Android themed / monochrome:** add `app-icons/android-adaptive-monochrome.xml` as the `<monochrome>` layer (wired as `drawable/ic_launcher_monochrome.xml` in the app). It is a single-colour Cast Plate mask whose R and rivet are true transparent cut-outs (`fillType="evenOdd"`), so Android 13+ can tint it from the user's wallpaper/theme in light or dark. Do not bake colour, gradients or white knock-outs into this layer.
- **iOS appearances:** `AppIcon.appiconset` carries Light (default: Rust `#B8431C` tile + Bone plate), Dark (`rustyfiles-app-icon-dark.png`: transparent canvas with Bright Rust `#F27545` plate, system supplies the dark backdrop) and Tinted (`rustyfiles-app-icon-tinted.png`: opaque grayscale, light plate on black so the system maps its luminance to the user's tint). Keep the same Cast Plate geometry in all three.
- **Maskable:** `app-icons/rustyfiles-app-icon-maskable.svg` / `-512.png` (plate 50% of tile to respect the 80% safe circle).
- **Favicon and web/PWA:** `exports/favicon.ico`, `exports/favicon.svg`, `exports/favicon-16/32/48.png`, `exports/apple-touch-icon.png`, `exports/icon-192.png`, `exports/icon-512.png`, `exports/maskable-512.png`, `exports/site.webmanifest`, `exports/head-snippet.html`. These use the simplified small-size cut (no rivet hole) for clearer 16–48 px rendering.
- `exports/rustyfiles-app-icon*.svg/png` is the small-cut version generated from the symbol master; use `app-icons/rustyfiles-app-icon*` when you want the full rivet detail.

## 7. Don'ts

- Don't stretch, squash, rotate, skew or mirror the mark or lockups.
- Don't recolour outside the approved palette; don't apply gradients, shadows, bevels, glows, strokes or outlines.
- Don't redraw the R, change the 45° plate cut, move the punch hole, or close the negative-space counters.
- Don't place the plate on a background where the R cut-out loses contrast; switch to the reversed or dark-ground variant or use a Bone/Rust container.
- Don't place the full logo on a busy photo without a solid panel or the reversed variant on a calm area.
- Don't rearrange, resize or re-space the elements of a supplied lockup.
- Don't use the rivet version below 24 px; use the small-size cut.
- Don't add a tagline inside the master or put effects on type.

## 8. Contact

Brand design owner: **Sonic Star Solutions**. For usage questions, open an issue in the RustyFile Mobile repository or contact the maintainer. Master files live in `masters/`; production exports in `logo/`, `app-icons/` and `exports/`.
