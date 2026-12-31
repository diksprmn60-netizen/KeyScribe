# KeyScribe

KeyScribe is a native Android keyboard / Input Method Editor (IME) and offline-first document scanning suite built with Kotlin, Jetpack Compose, and Material 3.

> This repository is under active development. Debug builds from GitHub Actions use an ephemeral signing key and are intended for testing rather than store publication.

## Current version

- **Product version (`VERSION`)**: `1.1.0`
- **Android `versionName`**: `1.1.0` (`1.1.0-debug` for debug APKs)
- **Android `versionCode`**: `2`
- **CI artifact naming**: `KeyScribe-v1.1.0-debug+ci.<run>-<sha>.apk` + `build-info.txt`

The canonical version lives in root [VERSION](VERSION) and must match `versionName` in `app/build.gradle.kts` (`bash scripts/verify-version.sh`).

## Progress & implemented features

### Keyboard & Personalization
- **Deck-based Settings Hub**: 8 calm, focused setup decks (`Setup & Privacy`, `Layout & Style`, `Themes & Width`, `Typing & AI`, `Haptics`, `Toolbar & Packs`, `Voice & Mini`, `Storage & Updates`).
- **Layout Presets & T9**: Resize keys and toolbars; switch between Google, Samsung, iOS, Fleksy, and **T9 nine-key** presets.
- **Quick Paste & Mini Prompter**: Toolbar Quick Paste action plus a temporary clipboard preview pill that disappears after pasting.
- **Gboard-Style Clipboard Manager**: Auto-save copied text with an **ON/OFF toggle**, separate **Pinned** and **Recent** 2-column snippet grids, live search, Clear Unpinned confirmation, Delete with Undo, duplicate bumping, and automatic password/incognito/sensitive-clip skipping.
- **Optional Gemini AI (BYOK)**: Users can optionally paste their own Gemini API key (with visibility toggle and security disclaimer) instead of supplying `google-services.json`.

### Pro Scanner-to-PDF & Offline AI OCR
- **Capture & Cleanup**: Edge detection, 4-corner perspective crop, curved book-page de-warp, shadow removal & B&W filters, and a **Magic Eraser** brush with Undo/Redo/Clear.
- **Offline AI OCR & Handwriting Packs**: Built-in offline Latin print OCR plus downloadable Play Services script packs (Chinese, Japanese, Korean, Devanagari) and downloadable ML Kit Digital Ink handwriting models.
- **Editing, Markup & Security**: Pen, translucent Highlighter, **permanent Redaction Box** (removes pixels and intersecting OCR text from exports), reusable **Drawable Signature Stamp**, **AES-128-CBC** password-locked searchable PDFs (`3 Tr` invisible text layer), and optional **AES-256-GCM** encrypted on-device scan vault.
- **Smart Export & Cloud Routing**: Auto-suggested filenames (dates, invoice/ref numbers, headings) with category tags, watermark-free export to **PDF, DOCX, TXT, and JPG** with compression presets & live size estimates, and one-tap **Share / Cloud** & **Save As** (SAF) routing.

### In-App Guide & Companion Apps
- **Guide tab (`Guide`)**: Illustrated overview of KeyScribe features, step-by-step how-to walkthroughs, live version info, and companion app details for **Lectio** and **Lectio Web PWA**.

### Pending / Next Up
- **Lectio & Lectio Web PWA Data Compatibility (Pending)**: Align KeyScribe's file naming pattern, database schema, and folder structure with **Lectio** and **Lectio Web PWA** so exported/saved items can be read directly as native Lectio data. *(Waiting on exact Lectio schema, naming, and folder specification.)*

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

