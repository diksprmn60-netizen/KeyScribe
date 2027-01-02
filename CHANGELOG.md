# Changelog

All notable changes to KeyScribe are documented here. This project follows [Semantic Versioning](docs/VERSIONING.md).

## [Unreleased]

### Pending
- **Lectio & Lectio Web PWA compatibility**: align file naming, database schema, and folder structure once the Lectio specification is supplied.
- **Physical device & Smart TV QA matrix**: validate Bluetooth HID, Wi-Fi LAN receiver, CameraX OCR, and Notch camera-cutout overlays on physical devices via GitHub Discussions & Issue compatibility reports.

## [1.4.0] - 2027-01-02

### Added
- **Offline EN↔ID Phrase Translator (`OfflineTranslator`, `InlineTranslatePanel`)**:
  - Added 100% offline longest-match phrase & word translation (`AUTO`, `EN→ID`, `ID→EN`) with capitalization/punctuation preservation and zero network/AI calls (honestly badged **Offline Phrase Engine**).
  - Added `KeyboardMode.TRANSLATE` and `ToolbarTool.TRANSLATE` inline panel inside the keyboard with **"From Field"** pull (`getSelectedOrSurroundingText()`), **Insert**, **Replace**, swap, and copy actions.
  - Added 1-tap **Translate** triggers inside **`ClipsHistoryPanel`** (preview & text clip tiles) and **`MacrosQuickPanel`** (each macro card).
- **Vault At-Rest Encryption (`VaultCrypto`, `KS-007`)**:
  - Added AndroidKeyStore AES-256-GCM encryption (`ENCv1:` envelope) for clipboard vault text fields (`ClipboardVaultRepository`) and saved history notes (`HistoryRepository`) with transparent passthrough for legacy plaintext Room v4 rows and in-memory dedup for encrypted clips.
- **Unified Backup & Restore (`KeyScribeBackupManager`)**:
  - Added schema v2 JSON export/import covering **Quick Text Snippets / Macros**, **Auto-Correct Rules**, **History**, and decrypted **Clipboard Vault** text.
  - Added optional passphrase-encrypted **`.ksb`** backup export/import using `PBKDF2WithHmacSHA256` (100k iterations) + `AES-256-GCM`, wired into both **`TextShortcutsSettingsSection`** and **Settings → Storage & Updates**.
- **Math Handwriting Pad Expansion, Scribble-to-Erase & PEMDAS/BODMAS Steps**:
  - Added reusable `MathInkCanvasSection` with taller `180.dp` default height, bottom drag-resize handle (`120..360.dp`, persisted via `SettingsRepository.mathCanvasHeightDp`), in-place Expand/Collapse mode (safe inside `InputMethodService` windows), and `BackHandler`.
  - Added pure-Kotlin `ScribbleEraseDetector` (zig-zag over existing stroke erases only overlapping strokes with haptic feedback, subtle notice pill, and snapshot Undo) plus persisted **`Auto-Clear`** toggle pill (`mathAutoClearOnInsert`).
  - Upgraded `MathInkRecognizer` angle-based `isDiagonal` check and `applyMultiplyCrossCheck` to prioritize `*` over misread `+` when a handwritten `×` cluster is detected (e.g., `2 + 2 × 4` ranks `2 + 2 * 4` first instead of `2 + 2 + 4`).
  - Added AST-driven **`buildPemdasSteps`** in `OnDeviceMathEngine` emitting ordered **Parentheses / Exponent (Orders) / Multiply / Divide / Add / Subtract** reduction steps and auto-expanding steps for multi-operator results.
  - Added unit tests: `ScribbleEraseDetectorTest` and `PemdasAndOperatorTest`.
- **Clipboard History Drawer & Adaptive Keyboard Layout Studio**:
  - Added slide-up `ClipboardDrawerOverlay` accessible from the persistent Paste bar with **Pinned**, **Recent**, and **Templates** tabs, search, quick-add composers, starter macro loader, and macro variable resolution.
  - Added `KeyboardLayoutStudioScreen` with drag/pinch resizing, separate saved **Portrait** and **Landscape** dimension profiles (`OrientationLayoutProfile`), Gboard-compact landscape sizing, and EN/ID JSON UI language asset packs.
- **50 Expression Packs, Die-Cut Stickers & Complete Wiki Feature Gallery**:
  - Added `isDieCut` transparent borderless rendering in `StickerRenderer`, `ExpressionPanel`, and prediction chips so character stickers match native Telegram/WhatsApp/LINE style (no dark box frame or caption pill).
  - Added **6 new die-cut character packs** (`24` unique transparent `320×320` PNG artworks sliced from clean sticker sheets): animated **Mochi Bears GIF**, **Meme Cats GIF**, **Shiba Hype GIF** + static **Reaction Blobs**, **Capybara Chill**, and **Chibi Dumpling** (catalog expanded from `44` → **`50` packs**: `13` Emoji, `24` Stickers, `13` Emoticons).
  - Created `docs/wiki/Feature-Gallery.md` and generated feature screenshots + looping animated GIF demos covering every KeyScribe feature in `src/assets/images/`.

### Changed & Cleaned Up
- Removed dead unreachable online-math code from `InkAndMathPanel.kt` and centered handwriting ink panel (`widthIn(max = 720.dp)`).
- Replaced deprecated `Icons.Filled.MenuBook` with `Icons.AutoMirrored.Filled.MenuBook` in `GuideScreen.kt` and `MainActivity.kt`.
- Added adaptive tablet/foldable centering (`widthIn(max = 600.dp)` / `720.dp`) and `48.dp` min touch targets across `InlineTranslatePanel`, `MacrosQuickPanel`, and `ClipsHistoryPanel`.
- Documented reserved `overlayXFraction` / `overlayYFraction` preferences in `SettingsRepository.kt`.
- Added unit & Robolectric (SDK 35) tests: `OfflineTranslatorTest` and `VaultCryptoAndBackupTest`.
- Bumped version to **`1.4.0`** (`versionCode = 5`, debug `1.4.0-debug`).

## [1.3.0] - 2027-01-01

### Added
- **Offline Messy-Handwriting Math Solver**: enhanced `MathInputNormalizer`, `MathInkRecognizer` (ranked candidates, bracket/operator/lookalike normalization, double-operator collapse), `OnDeviceMathEngine`, and `MathSolverImePanel` with **Offline** badge, ranked offline solving, quick math symbols, and **Type** fallback when ink packs are missing.
- **Swipe-Based Precision Trackpad Mode**: added `PrecisionTrackpadMath` (velocity acceleration, soft axis lock, remainder-preserving accumulator, word/line boundary helpers), `InputController` word/line/selection APIs, `TrackpadPanel` **Char / Word / Line** granularity + **Fine / Med / Fast** presets, axis-lock rail, live selection count pill, and upgraded Spacebar trackpad.
- **On-Device Voice Dictation (ID & EN Built-In + Downloadable Packs)**: added direct QWERTY mic key (`key_open_voice`) with auto-start listening, core `id-ID` / `en-US` tier with Indonesian & English spoken commands (`baris baru`, `hapus kata`, `hapus baris`, `kirim`, `titik`, `koma`, `tanda tanya`), and expandable **`+ Lang`** downloadable offline packs drawer in `VoicePanel`.
- **ML Kit Document Scanner Inside Keyboard**: integrated direct keyboard-launched document scanning (`TrampolineActivity` + `DocumentOcrHelper`) with Photo Picker fallback and `ImeEventBus` text block insertion.
- **Context-Aware Emoji, Emoticon & Sticker Predictions**: added live contextual expression suggestion strip above QWERTY keys (`ContextualExpressionPredictor`) with privacy suppression and recent fallback.
- **Smart Clipboard History Manager**: refined in-keyboard saved snippet browsing, pinning, search, and quick re-insertion flow.
- **Settings Hub Version Card & Orderly Docs**: added live clickable `BuildConfig` version card on the Settings Hub (with `versionName`, `versionCode`, `buildType`, `applicationId`), updated `UpdateCenterRepository` with `on_device_math`, and added root `IMPLEMENTATION_PLAN.md` and `PROGRESS.md`.
- **Floating Desktop Notch HUD Overlay (`NotchHudPanels`)**: upgraded Dynamic Island notch and mini window chrome with `Actions`, `Toggles` (8 live switches synced to `SettingsRepository`), and `Status` telemetry tabs (`Offline`/`Firebase AI`/`BYOK Key`, input device state, clipboard/incognito badge, and active layout/style).
- **Wireless Multi-Mode External Controller (`com.example.remote`)**: phone & tablet remote studio turning Android devices into an external **Trackpad / Mouse**, **Numpad**, **Smart TV D-Pad + Media Keys**, **Dual-Stick Gamepad (Joypad)**, or **Compact Keyboard** via **Bluetooth HID** (`BluetoothHidDevice` composite descriptor) and **Wi-Fi LAN** (`NsdManager` + UDP/TCP + copyable Python companion receiver), with unified phone switcher, tablet split view (`>= 600.dp`), `RemoteConsoleActivity`, and `Work Laptop` / `Living Room TV` presets.
- **Phone & Tablet Showcase Renders & Animated Feature GIFs**: added `phone_notch_keyboard.jpg`, `tablet_remote_studio.jpg`, `tablet_scanner_decks.jpg`, and Nano Banana + FFmpeg stitched GIFs (`demo_desktop_notch.gif`, `demo_wireless_controller.gif`, `demo_scanner_packs.gif`) in `src/assets/images/`.
- **Full Disclosure & Public Testing Community Pack**: added `docs/DISCLOSURE_AND_LIMITATIONS.md`, GitHub Issue & Discussion forms (`.github/ISSUE_TEMPLATE/`, `.github/DISCUSSION_TEMPLATE/`), complete GitHub Wiki Markdown source (`docs/wiki/`), `docs/GITHUB_PROJECT_SETUP.md`, and `scripts/setup-github-community.sh`.

### Fixed
- Rewired `SwipeGestureAction.CURSOR_WORD_LEFT` and `CURSOR_WORD_RIGHT` in `KeyScribeKeyboardRoot` from fixed `±5` character jumps to `controller.moveCursorByWord(±1)`.
- Unified voice `autoStartVoice = true` across QWERTY mic button, swipe gesture `OPEN_VOICE`, and Notch `onQuickVoice`.
- Reused `fallbackSettingsRepo` in `ClipsHistoryPanel` instead of creating a duplicate `SettingsRepository` instance.
- Added `refreshWordContext()` after `performEnterOrAction()` and mutating `performContextAction` (`CUT`/`PASTE`/`UNDO`/`REDO`) in `KeyScribeImeService`.
- Aligned `.github/workflows/android-ci.yml` Firebase configuration step with `app/build.gradle.kts`'s optional `google-services.json` guard and recorded Firebase status in `build-info.txt`.
- Removed stale hardcoded `"1.2.0"` and `"Schema v4"` strings in `UpdateCenterRepository`, fixed stale backup export filename (`v2` → `Schema v4`), and removed outdated Math Solver roadmap claims in `README.md`, `GuideScreen.kt`, and `docs/DISCLOSURE_AND_LIMITATIONS.md`.
- Bumped application version to `1.3.0` (`versionCode = 4`, debug `1.3.0-debug`) with `applicationId` preserved as `com.aistudio.keyscribe.kvnqtx`.


## [1.2.0] - 2027-01-01

### Added
- **Dynamic Island Floating Notch**: top-notch overlay anchored to the camera cutout with smooth spring/fling pull-off physics, live audio waveform, status text, and quick actions (**Expand**, **Voice**, **Capture & Pin**, **Scan**, **Math Solver**, and **Settings**), with safe fallback when overlay permission is disabled.
- **Calm Sub-Settings Architecture**: split dense configuration groups (`Layout & Style`, `Themes & Width`, `Typing & AI`, `Haptics`, `Toolbar & Packs`, `Voice & Mini`, `Storage & Updates`) into dedicated drill-down sub-pages with `BackHandler` navigation.
- **Directional Keyboard Swipe Gestures**: new `Swipe Gestures & Shortcuts` sub-setting to customize swipe Left/Right/Up/Down actions (e.g., swipe left to delete word, swipe down to collapse into the Dynamic Island), sensitivity threshold, and continuous Backspace swipe-to-delete-word.
- **User Dictionary & Gen Z Indonesian Slang**: `User Dictionary & Gen Z Slang` sub-setting with separate `Shortcut Words` and `Auto-Correct` tabs, search, rename-safe add/edit/delete CRUD, and one-tap **Gen Z Indo Kekinian** lexicon & shorthand auto-fix loader (`TextPredictionEngine` updated with Indonesian Gen Z words, bigrams, and English `"key"` lexicon fix).
- **44 Expression Packs & Indonesian Nano Banana GIF Stickers**: expanded catalog from 40 to **44 packs** (`13 Emoji`, `18 Stickers`, `13 Emoticons`), adding 4 animated GIF89a packs with custom Nano Banana artwork for Indonesian youth culture (**Kantoran ID GIF**, **Anak Kuliahan GIF**, **Budak Korporat GIF**, and **Pengangguran GIF**) and adaptive caption scaling in `StickerRenderer`.
- **Dynamic Island Concept Attribution**: added credit and direct Reddit link for **Nochu** (`nochu.app`) by **u/Abster2970** (`r/SideProject`) in the in-app **Guide** tab, **Dynamic Island & Auto-Collapse** sub-setting, and `README.md`.
- **Feature Showcase Screenshots & Direct Debug APK Release**: added 4 app/feature screenshots to `src/assets/images/` embedded in `README.md` and configured `.github/workflows/android-ci.yml` to publish `KeyScribe-debug-latest.apk` to GitHub Releases on `main` pushes.
- **Unit & Robolectric Tests**: added `KeyboardSwipeGesturesTest` and `UserDictionaryGenZTest`, and updated `TextPredictionAndShortcutsTest` to cover all 44 packs and the 4 Indonesian Nano Banana GIF packs.

### Changed
- Clarified the scanner's implemented offline OCR/barcode capabilities versus planned offline translation and math solving in the README and Guide / About screen.
- Documented that Google on-device components are task-specific local providers and Gemini is an explicitly enabled optional online assistant.
- Expanded user-facing version semantics for product version, Android version code, debug builds, and CI traceability.
- Added bulk clipboard export to Android note apps with selection/all-items actions and an explicit keep-or-remove choice after the share sheet closes.
- Bumped application version to `1.2.0` (`versionCode = 3`) with `applicationId` preserved as `com.aistudio.keyscribe.kvnqtx`.

## [1.1.0] - 2026-12-31

### Added
- **Guide & Companion Apps module**: in-app visual guide tab (`Guide`) with custom generated illustrations explaining KeyScribe features, step-by-step usage, live APK version badge, and companion overview for **Lectio** & **Lectio Web PWA**.
- **Gboard-style Clipboard Manager**: automatic text-history capture with ON/OFF toggle, separate `Pinned` and `Recent` 2-column snippet grids, live search, Clear Unpinned confirmation, Delete with Undo, deduplication, and sensitive/password/incognito suppression.
- **Quick Paste & Mini Prompter**: toolbar Quick Paste button plus a temporary clipboard prompter strip that automatically disappears after pasting.
- **Pro Scanner-to-PDF Suite**: edge detection, 4-corner perspective crop, curved book-page de-warp, shadow removal & B&W filters, Magic Eraser brush (Undo/Redo/Clear), Pen/Highlighter/permanent Redaction Box (strips pixels and intersecting OCR text), reusable Drawable Signature Stamp, smart date/invoice/title filename suggestions & category tags, watermark-free export to **PDF, DOCX, TXT, and JPG** with compression presets & live size estimate, **AES-128-CBC** password-locked searchable PDFs, optional **AES-256-GCM** encrypted on-device scan vault, and Share sheet / SAF Save As cloud routing.
- **Offline AI OCR & Handwriting Model Manager**: built-in offline Latin print OCR plus downloadable Play Services script packs (Chinese, Japanese, Korean, Devanagari) and downloadable ML Kit Digital Ink handwriting models.
- **Keyboard Layout Presets & T9**: separate Layout & Style deck with button/toolbar resizing and presets for Google (Gboard), Samsung, iOS, Fleksy, and T9 nine-key.
- **Deck-based Settings hub**: reorganized into 8 calm, focused setup decks (`Setup`, `Layout`, `Themes`, `Typing`, `Haptics`, `Toolbar`, `Voice`, `Storage`).
- **BYOK Gemini API key option**: optional user-supplied Gemini API key stored locally with visible paste preview and security/leakage disclaimer.
- **Unit tests**: added pure JVM test coverage for `ClipboardAutoSavePolicy`, `SmartNamingHelper`, and `DocumentExportEngine` / `PdfSecurityAndWriter`.

### Fixed
- Fixed Play Services `ModuleInstallClient` / `ModuleAvailabilityResponse` method calls (`installModules` and `areModulesAvailable`) in `OfflineOcrModelManager`.
- Tightened invoice/receipt reference regex matching to stay on a single line and require a digit; preserved separator underscores when sanitizing slashes in exported filenames.
- Forced US locale for PDF xref byte-offset formatting and updated ISO 32000-1 encryption permissions flags to match print, copy, and accessibility allowances.
- Removed redundant nullable safe calls in voice recognizer cleanup and an unnecessary connection fallback in the media downloader.
- Replaced deprecated directional Compose icons with their AutoMirrored equivalents.

### Fixed
- Enforce Clipboard Vault aggregate quota using actual copied URI bytes.
- Prevent downloaded media from bypassing the configured total Vault quota.
- Avoid evicting existing unpinned Vault entries when pinned data means the incoming item still cannot fit.
- Correct the CI Android SDK package identifier: API 37 is installed as `platforms;android-37.0`, not `platforms;android-37`.
- Run the generic Robolectric resource test against Android API 35, which is compatible with the CI JDK 17; API 36 Robolectric tests require JDK 21.

### Added
- Provider-neutral Math Solver adapter contract, capability-based routing, bounded requests, execution timeout, and provider failure-mode tests; no CAS engine is bundled yet.
- Math Solver adapter integration and licensing guide; MIT is the intended license for original KeyScribe code, pending repository LICENSE metadata finalization.
- Optional MaxMath user-provided engine policy and preparation guide; MaxMath is not a default APK dependency.
- Math Solver source register with upstream repository, build, architecture and license references.
- Full Math Solver technical design, phased implementation plan, and preliminary third-party license audit.
- Bounded Unicode math-input normalization with unit tests for operators, superscripts, and invalid input.
- Indonesian Digital Ink text-recognition default (id); unavailable Indonesian models no longer silently fall back to English.
- GitHub Actions validation triggers for feature branches and pull requests targeting audit branches.
- GitHub Actions workflow for Android unit tests and debug APK packaging.
- Explicitly request only the available `platform-tools` package during SDK setup; the retired Google SDK `tools` package is no longer requested.
- Upgrade GitHub Actions dependencies to Node.js 24-compatible releases: checkout v7, setup-java v6, setup-gradle v6, setup-android v4, and upload-artifact v7.
- Clipboard Vault quota policy unit tests.
- Build instructions, static audit register, versioning policy, and development workflow documentation.
- Debug APK version identity: Android package metadata uses the `-debug` version suffix; CI APK filename includes SemVer, CI run number, and short Git commit; artifact includes a build-info manifest.

### Security
- CI generates a temporary debug signing key; no signing key is committed.
- Firebase configuration can be injected using a protected GitHub Actions secret.

## [1.0.0] - Development baseline

- Initial repository version baseline. This entry does not imply production release approval or completion of device QA.
