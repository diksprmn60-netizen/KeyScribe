# KeyScribe

KeyScribe is a native Android keyboard / Input Method Editor (IME) and offline-first document scanning suite built with Kotlin, Jetpack Compose, and Material 3.

> This repository is under active development. Debug builds from GitHub Actions use an ephemeral signing key and are intended for testing rather than store publication.

## Current version

- **Product version (`VERSION`)**: `1.2.0`
- **Android `versionName`**: `1.2.0` (`1.2.0-debug` for debug APKs)
- **Android `versionCode`**: `3`
- **CI artifact naming**: `KeyScribe-v1.2.0-debug+ci.<run>-<sha>.apk` + `build-info.txt`

The canonical version lives in root [VERSION](VERSION) and must match `versionName` in `app/build.gradle.kts` (`bash scripts/verify-version.sh`). In Help / About, the product version names the release baseline, `versionCode` orders Android updates, and `-debug` marks a test build.

## Debug APK download

- **Direct Debug APK (GitHub `debug-latest` Release)**: [Download KeyScribe-debug-latest.apk](https://github.com/diksprmn60-netizen/KeyScribe/releases/download/debug-latest/KeyScribe-debug-latest.apk) *(auto-published by Android CI on pushes to `main` or manual dispatch)*
- **All GitHub Releases & Build Info**: [KeyScribe Releases](https://github.com/diksprmn60-netizen/KeyScribe/releases) · [CI Workflow Runs](https://github.com/diksprmn60-netizen/KeyScribe/actions/workflows/android-ci.yml)
- **Package ID**: `com.aistudio.keyscribe.kvnqtx` · **Version**: `1.2.0-debug` (`versionCode` `3`)

> Note: CI debug APKs are signed with an ephemeral debug key—uninstall any earlier CI debug build before installing a newer one.

## Screenshots & features

| Dynamic Island Floating Notch | Keyboard & Indonesian Nano Banana GIF Stickers |
| :---: | :---: |
| ![KeyScribe Dynamic Island Overlay](src/assets/images/screenshot_dynamic_island_1798857871354.jpg) | ![KeyScribe Keyboard & Stickers](src/assets/images/screenshot_keyboard_stickers_1798857873520.jpg) |
| **Smart Scanner & Math Solver** | **Deck Settings, Swipe Gestures & Gen Z Dictionary** |
| ![KeyScribe Scanner & Math Solver](src/assets/images/screenshot_scanner_math_1798857873688.jpg) | ![KeyScribe Settings & Sub-Pages](src/assets/images/screenshot_settings_subpages_1798857873625.jpg) |

## Progress & implemented features

### Keyboard & Personalization
- **Dynamic Island Floating Notch**: Top-notch floating overlay anchored near the front camera cutout with pull-off/fling drag physics, live voice waveform, status indicator, and one-tap **Expand**, **Voice**, **Capture & Pin**, **Scan**, **Math Solver**, and **Settings** actions (with safe fallback when System Overlay permission is off).
- **Deck-based Settings & Calm Sub-Settings**: 8 focused setup decks (`Setup & Privacy`, `Layout & Style`, `Themes & Width`, `Typing & AI`, `Haptics`, `Toolbar & Packs`, `Voice & Mini`, `Storage & Updates`) with dedicated drill-down sub-pages for dense tuning controls.
- **Custom Directional Swipe Gestures**: Configurable per-direction keyboard gestures (swipe left to delete word, swipe down to collapse into the Dynamic Island, swipe sensitivity threshold, and Backspace slide-to-delete-word).
- **User Dictionary & Gen Z Indonesian Lexicon**: Dedicated custom Shortcut Words & Auto-Correction manager (add, edit, rename, search, delete) plus one-tap **Gen Z Indo Kekinian** slang & shorthand pack alongside bilingual EN/ID next-word predictions.
- **44 Offline Expression Packs (incl. Nano Banana Animated GIFs)**: **13 Emoji**, **18 Sticker** (static PNG & looping GIF89a), and **13 Emoticon** packs—featuring 8 Nano Banana GIF packs including 4 Indonesian youth packs (**Kantoran ID GIF**, **Anak Kuliahan GIF**, **Budak Korporat GIF**, and **Pengangguran GIF**).
- **Layout Presets & T9**: Resize the keyboard pad and keys, including a **Large Thumb** preset; reorder toolbar tools and switch between Google, Samsung, iOS, Fleksy, and **T9 nine-key** presets.
- **Phone & Tablet Layouts**: The app uses a navigation rail on wider windows, a three-column Settings hub on tablet-sized windows, and adaptive split keyboard rows on wide touch layouts. Extra-wide keyboards are centered and capped; a connected physical keyboard keeps KeyScribe's quick-action mini pill available by default.
- **Quick Paste & Mini Prompter**: Reposition the temporary clipboard preview bar and keep the Quick Paste action wherever it fits in the toolbar order.
- **Gboard-Style Clipboard Manager**: Auto-save copied text with an **ON/OFF toggle**, separate **Pinned** and **Recent** 2-column snippet grids, live search, bulk export of selected/all clips through Android sharing, keep-or-remove cleanup choice, Clear Unpinned confirmation, Delete with Undo, duplicate bumping, and automatic password/incognito/sensitive-clip skipping.
- **Google on-device backup**: Google ML Kit and supported Android on-device services handle local OCR, QR/barcode, and installed recognition packs. These are task-specific offline tools, not a Google Cloud AI provider or general-purpose solver.
- **Optional Gemini AI (BYOK)**: Gemini is a user-invoked online assistant for supported tasks. It is not required for offline keyboard or scanner basics; the planned translation and local math providers stay primary, with Gemini secondary and only used when Online AI is enabled.

### Pro Scanner-to-PDF & Offline AI OCR
- **Capture & Cleanup**: Edge detection, 4-corner perspective crop, curved book-page de-warp, shadow removal & B&W filters, and a **Magic Eraser** brush with Undo/Redo/Clear.
- **Offline AI OCR & Handwriting Packs**: Built-in offline Latin print OCR plus downloadable Play Services script packs (Chinese, Japanese, Korean, Devanagari) and downloadable ML Kit Digital Ink handwriting models.
- **Scanner status**: Photo/image capture, local OCR, QR/barcode scanning, and searchable PDF text layers are implemented. Offline Indonesian/English translation and an integrated local math solver are planned; handwritten formula-to-LaTeX recognition needs a separate math-specific recognizer.
- **Editing, Markup & Security**: Pen, translucent Highlighter, **permanent Redaction Box** (removes pixels and intersecting OCR text from exports), reusable **Drawable Signature Stamp**, **AES-128-CBC** password-locked searchable PDFs (`3 Tr` invisible text layer), and optional **AES-256-GCM** encrypted on-device scan vault.
- **Smart Export & Cloud Routing**: Auto-suggested filenames (dates, invoice/ref numbers, headings) with category tags, watermark-free export to **PDF, DOCX, TXT, and JPG** with compression presets & live size estimates, and one-tap **Share / Cloud** & **Save As** (SAF) routing.

### In-App Guide & Companion Apps
- **Guide tab (`Guide`)**: Illustrated overview of KeyScribe features, step-by-step how-to walkthroughs, live version info, and companion app details for **Lectio** and **Lectio Web PWA**.
- **Offline scanner roadmap**: See [Scanner implementation plan](docs/SCANNER_IMPLEMENTATION_PLAN.md) for the planned translation and offline math pipeline, and [Math Solver design](docs/MATH_SOLVER_DESIGN.md) for solver provider status.

### Pending / Next Up
- **Lectio & Lectio Web PWA Data Compatibility (Pending)**: Align KeyScribe's file naming pattern, database schema, and folder structure with **Lectio** and **Lectio Web PWA** so exported/saved items can be read directly as native Lectio data. *(Waiting on exact Lectio schema, naming, and folder specification.)*

## Credits & Attribution

- **Dynamic Island Pull-Off Notch Concept**: Inspired by **Nochu** ([nochu.app](https://nochu.app) · [Original Reddit r/SideProject post](https://www.reddit.com/r/SideProject/s/9Qznu84riw)) created by **u/Abster2970** (`r/SideProject`). Full attribution and the clickable link are also included inside the app on the **Guide** tab and in **Settings → Voice & Mini → Dynamic Island & Auto-Collapse**.

## Local verification & GitHub CI

```bash
bash scripts/verify-version.sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

GitHub Actions (`.github/workflows/android-ci.yml`) validates version metadata, runs unit/Robolectric tests offline using cached SDK 35 runtime artifacts, builds the debug APK, and uploads the versioned APK alongside `build-info.txt`.

## Project documentation

- [Build instructions](docs/BUILDING.md)
- [Development and change-control workflow](docs/DEVELOPMENT_WORKFLOW.md)
- [Versioning policy](docs/VERSIONING.md)
- [Changelog](CHANGELOG.md)
- [Static audit and remediation register](docs/AUDIT_REMEDIATION_REGISTER.md)

## Development rules

- Work on a dedicated branch; do not make routine commits directly to `main`.
- Open a Pull Request for every coherent change; keep work-in-progress PRs in Draft.
- Add regression tests and update documentation/changelog as applicable.
- Do not commit Firebase configuration, API keys, tokens, keystores, or passwords.
- Do not publish an APK as a production release until CI, device validation, privacy/security checks, and release signing are complete.

See [Development Workflow](docs/DEVELOPMENT_WORKFLOW.md) for the full process.

