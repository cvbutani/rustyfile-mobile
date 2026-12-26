# RustyDrive exports

Generated from `design/logo/` for the rename. The "R" plate symbol and the app launcher icons are unchanged.

| File | Goes to | Notes |
|---|---|---|
| `ic_splash_lockup.xml` | `androidApp/src/main/res/drawable/ic_splash_lockup.xml` (this repo) | Replace the file. Same 200×215 dp size and 160×172 viewport. |
| `LaunchLockup.png`, `LaunchLockup@2x.png`, `LaunchLockup@3x.png` | `iosApp/iosApp/Assets.xcassets/LaunchLockup.imageset/` (this repo) | Replace the three files; `Contents.json` stays. 200×215, 400×430, 600×645, Bone on transparent. |
| `rustydrive-icon-180.png` | server repo `frontend/public/` | `apple-touch-icon`. |
| `rustydrive-icon-192.png`, `rustydrive-icon-512.png` | server repo `frontend/public/` | Manifest icons with `"purpose": "any"`. Not drawn for a `maskable` circle crop. |
| `banner.png` | server repo `assets/banner.png` | 1261×722, same size as the old banner. Keep the file name. |
| `rustydrive-logo-horizontal-color.svg` | light backgrounds (web, site) | Rust plate, Ink wordmark, transparent. |
| `rustydrive-logo-horizontal-color-dark.svg` | dark backgrounds (web, site) | Bright Rust plate, Charcoal wordmark, transparent. |

Other variants (ink, white, reversed, stacked, wordmark only, title-case "RustyDrive" wordmark) are in `design/logo/logo/`.
The horizontal lockup is now 1043×256. The old file was 1276×256 with empty space on the right, so check any fixed `width`/`height` where it is used.
