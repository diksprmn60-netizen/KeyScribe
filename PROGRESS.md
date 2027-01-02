# KeyScribe Progress Log

**Last Updated:** 2027-01-02  
**Current Version:** `1.4.0` (`1.4.0-debug`, `versionCode = 5`, `com.aistudio.keyscribe.kvnqtx`)  
**Verification Status:** `BUILD SUCCESSFUL` · **194 / 194** JVM/Robolectric tests passing (**44 suites**) · **5 / 5** Python bot sync tests passing · `verify-version.sh` passing

---

## Latest Verification Evidence

| Check | Command | Exact Result |
| :--- | :--- | :--- |
| **Version Sync** | `bash scripts/verify-version.sh` | `Version metadata consistent: 1.4.0` |
| **Android Unit & Robolectric Tests** | `./gradlew :app:testDebugUnitTest` | `44 suites · 194 tests · 0 failures · 0 errors · 0 skipped` |
| **Applet Compilation** | `compile_applet` | `Build succeeded - the applet is compiled` |
| **Community Bot Tests** | `python3 -m unittest scripts/test_bot_sync.py` | `5 tests · OK` |
| **Play Policy Static Scan** | Grep for broad storage & DCL APIs | Clean (no `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `DexClassLoader`, `PathClassLoader`) |

> **Honest Testing Boundary:** All checks above ran inside the cloud Linux build environment (no ADB or live physical Android device/emulator). Live IME host-app quirks, Bluetooth HID TV pairing, CameraX focus, and overlay cutout offsets remain queued for physical-device QA.

---

## Feature Delivery Tracker

| Feature | Status | Key Files | Tests |
| :--- | :---: | :--- | :--- |
| ML Kit Document Scanner inside keyboard (+ Photo Picker fallback) | **Done** | `TrampolineActivity.kt`, `ScanAndClipsPanel.kt`, `DocumentOcrHelper.kt` | `DocumentScanBridgeTest` |
| Context-aware Emoji, Emoticon & Sticker predictions + 44 packs | **Done** | `ContextualExpressionPredictor.kt`, `KeyScribeKeyboardRoot.kt`, `ExpressionPanel.kt` | `ContextualExpressionPredictorTest`, `TextPredictionAndShortcutsTest` |
| Smart Clipboard History Manager & Quick Paste prompter | **Done** | `ClipsHistoryPanel.kt`, `ClipboardVaultRepository.kt`, `ClipboardPrompter.kt` | `ClipboardAutoSaveLogicTest`, `ClipboardVaultQuotaTest`, `SmartClipboardClassifierTest`, `ClipboardPrompterHelperTest` |
| Offline Messy-Handwriting Math Solver | **Done** | `MathInputNormalizer.kt`, `MathInkRecognizer.kt`, `OnDeviceMathEngine.kt`, `MathSolverImePanel.kt` | `MessyOfflineMathTest`, `MathInkRecognizerTest`, `MathInputNormalizerTest`, `OnDeviceMathEngineTest`, `MathSolverRouterTest`, `MessyMathSolverModuleTest` |
| Swipe-Based Precision Trackpad Mode | **Done** | `PrecisionTrackpadMath.kt`, `TrackpadPanel.kt`, `QwertyKeyboardPanel.kt`, `KeyScribeImeService.kt`, `PlaygroundScreen.kt` | `PrecisionTrackpadMathTest` |
| On-Device Voice Dictation (ID & EN built-in + downloadable packs) | **Done** | `VoiceLanguageManager.kt`, `VoiceDictationEngine.kt`, `VoicePanel.kt`, `QwertyKeyboardPanel.kt`, `SettingsVoiceStoragePanels.kt` | `VoiceDictationSupportTest` |
| In-App Versioning (Settings Hub + Guide + Update Center) | **Done** | `SettingsScreen.kt`, `GuideScreen.kt`, `UpdateCenterRepository.kt`, `AppUpdateManager.kt` | `AppUpdateManagerTest` |
| Dynamic Island Floating Notch HUD + Wireless Controller | **Done** | `DynamicIslandNotch.kt`, `NotchHudPanels.kt`, `FloatingOverlayService.kt`, `remote/*` | `DynamicIslandNotchTest`, `RemoteControllerTest` |
| Quick Text Snippets / Macros | **Done** | `TextShortcutsRepository.kt`, `MacrosQuickPanel.kt`, `TextShortcutsSettingsSection.kt` | `TextMacrosTest` |
| Offline EN↔ID Phrase Translator (Inline + Clips + Macros) | **Done** | `OfflineTranslator.kt`, `InlineTranslatePanel.kt`, `ClipsHistoryPanel.kt`, `MacrosQuickPanel.kt`, `KeyScribeKeyboardRoot.kt` | `OfflineTranslatorTest` |
| Vault AES-256-GCM Encryption & Backup/Restore (`.json` / `.ksb`) | **Done** | `VaultCrypto.kt`, `KeyScribeBackupManager.kt`, `ClipboardVaultRepository.kt`, `HistoryDatabase.kt`, `TextShortcutsSettingsSection.kt`, `SettingsScreen.kt` | `VaultCryptoAndBackupTest` |
| Lectio / Lectio Web PWA Compatibility | Pending Spec | `GuideScreen.kt` | — |

---

## Whole-App Audit Findings & Fixes (`v1.3.0`)

### Fixed in This Audit
1. **Disconnected word-level swipe gestures (`KeyScribeKeyboardRoot.kt`)**: `SwipeGestureAction.CURSOR_WORD_LEFT` and `CURSOR_WORD_RIGHT` previously jumped a fixed ±5 characters via `moveCursor(±5, 0)`. Rewired to precision `controller.moveCursorByWord(±1, extendSelection = false)`.
2. **Inconsistent voice auto-start UX (`KeyScribeKeyboardRoot.kt`)**: Opening Voice via `SwipeGestureAction.OPEN_VOICE` or `CollapsedCornerPill.onQuickVoice` did not set `autoStartVoice = true` (unlike the QWERTY mic key). Unified all three entry points.
3. **Duplicate `SettingsRepository` allocation (`KeyScribeKeyboardRoot.kt`)**: `ClipsHistoryPanel` fallback created a fresh `SettingsRepository(context)` instead of reusing `fallbackSettingsRepo`. Reused existing instance.
4. **Stale word/prediction context after Enter & edit actions (`KeyScribeImeService.kt`)**: `performEnterOrAction()` and mutating `performContextAction` (`CUT`, `PASTE`, `UNDO`, `REDO`) did not call `refreshWordContext()`, leaving prediction and contextual emoji bars stale. Added `refreshWordContext()` calls.
5. **Outdated & hardcoded Update Center entries (`UpdateCenterRepository.kt`)**: Added missing `on_device_math` entry, interpolated `KeyScribeDatabase.CURRENT_SCHEMA_VERSION`, removed hardcoded `"1.2.0"` from `expression_packs_catalog`, and updated `app_core` + `on_device_speech` descriptions.
6. **Stale Guide feature copy & missing package ID (`GuideScreen.kt`)**: Removed outdated claim that local math solving was planned; added Precision Trackpad and Bilingual Voice Dictation cards; added `BuildConfig.APPLICATION_ID` to `AppVersionCard`.
7. **Missing Settings Hub version badge & stale backup filename (`SettingsScreen.kt`)**: Added clickable **KeyScribe v1.3.0-debug · Code 4** card on the Settings Hub linking to `Storage & Updates -> Versions & Updates`; updated JSON export filename from hardcoded `v2` to `KeyScribeDatabase.CURRENT_SCHEMA_VERSION` (`v4`).
8. **CI Firebase pipeline mismatch (`.github/workflows/android-ci.yml`)**: Workflow previously exited with code 1 when `GOOGLE_SERVICES_JSON` secret was absent on push/dispatch, contradicting `app/build.gradle.kts`'s optional Google Services guard. Updated to warn cleanly and record `Firebase config:` status in `dist/build-info.txt`.
9. **Version drift across repo**: Aligned `VERSION`, `app/build.gradle.kts` (`versionCode = 4`, `versionName = "1.3.0"`), `scripts/bot_sync_wiki.py`, GitHub templates, `CHANGELOG.md`, `README.md`, `docs/VERSIONING.md`, `docs/BUILDING.md`, `docs/DISCLOSURE_AND_LIMITATIONS.md`, `docs/GITHUB_PROJECT_SETUP.md`, and `docs/wiki/Home.md`.

### Observed Non-Blocking Tech Debt (Tracked, Left Untouched)
- `SettingsRepository.kt`: `overlayXFraction` and `overlayYFraction` are stored (2 of 100 settings fields) but not currently read outside `SettingsRepository`. (All other **98 / 100** fields are actively wired!)
- `InkAndMathPanel.kt`: Because `if (isMathMode) { MathSolverImePanel(...); return }` runs first, the legacy online-only math helper block further down the file is unreachable and can be pruned in a dedicated cleanup.
- `GuideScreen.kt`: 2 compiler warnings for deprecated `Icons.Filled.MenuBook` (suggesting `Icons.AutoMirrored.Filled.MenuBook`).
- `signingConfigs` & `debug.keystore`: Preserved strictly untouched per environment safety policy.

---

## Chronological Session Summary

1. **ML Kit Document Scanner in keyboard** — Wired launcher, `DocumentOcrHelper`, Photo Picker fallback, and `ScanAndClipsPanel` insertion flow.
2. **Contextual emoji/emoticon/sticker predictions** — Implemented `ContextualExpressionPredictor` and live QWERTY strip with privacy suppression.
3. **Smart clipboard history manager** — Enhanced `ClipsHistoryPanel` with quick re-insertion, pinned/recent separation, search, and privacy guards.
4. **Offline messy-handwriting math solver** — Expanded `MathInputNormalizer`, `MathInkRecognizer` candidate ranking & glyph normalization, `OnDeviceMathEngine` cleanup, and `MathSolverImePanel` offline badge + candidate fallback.
5. **Swipe-based precision trackpad mode** — Built `PrecisionTrackpadMath`, added word/line/selection APIs on `InputController`/`KeyScribeImeService`/`PlaygroundScreen`, upgraded `TrackpadPanel` + Spacebar trackpad.
6. **On-device voice dictation (ID & EN + packs)** — Added core `id-ID`/`en-US` tier in `VoiceLanguageManager`, bilingual spoken commands in `VoiceDictationEngine`, direct QWERTY mic button, and expandable `+ Lang` packs drawer in `VoicePanel`.
7. **Full-app audit, versioning alignment (`v1.3.0-debug`, code `4`), documentation overhaul, and verified debug APK build.**
