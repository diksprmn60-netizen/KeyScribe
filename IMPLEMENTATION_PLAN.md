# KeyScribe Implementation Plan

**Current Baseline:** `v1.3.0` (`1.3.0-debug`, `versionCode = 4`)  
**Package ID:** `com.aistudio.keyscribe.kvnqtx`  
**Stack:** Kotlin · Jetpack Compose · Material 3 · Room (KSP, Schema v4) · DataStore · CameraX · ML Kit · Optional Firebase AI Logic & Credential Manager · Bluetooth HID · NSD Wi-Fi LAN  
**SDK Targets:** `minSdk = 24` · `compileSdk = 37` · `targetSdk = 37` · Java 11 bytecode

---

## 1. Architecture & Module Map

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Edge-to-edge host app shell (Adaptive Nav Bar / Nav Rail >= 600.dp)
├── ai/                          # VoiceDictationEngine, VoiceLanguageManager, HandwritingRecognizer,
│                                # DocumentOcrHelper, OfflineOcrModelManager, GeminiModelRegistry,
│                                # KeyScribeAiRepository, UserApiKeyStore, GoogleAccountAuthManager,
│                                # DirectGeminiRestClient, TinyAsrPackManager
├── data/                        # SettingsRepository (100 prefs), HistoryDatabase (Room v4),
│                                # ClipboardVaultRepository, ImeEventBus, UpdateCenterRepository,
│                                # AppUpdateManager, AppLocaleManager, KeyboardSwipeGestures,
│                                # KeyboardStripOrder, ToolbarToolOrder, SmartClipboardClassifier
├── expression/                  # ExpressionPackCatalog (44 packs), ExpressionPackRepository,
│                                # ContextualExpressionPredictor, StickerRenderer
├── ime/                         # KeyScribeImeService, KeyScribeKeyboardRoot, QwertyKeyboardPanel,
│                                # T9KeyboardPanel, TrackpadPanel, PrecisionTrackpadMath,
│                                # MathSolverImePanel, InkAndMathPanel, VoicePanel,
│                                # ScanAndClipsPanel, ClipsHistoryPanel, ClipboardPrompter,
│                                # ExpressionPanel, DynamicIslandNotch, NotchHudPanels,
│                                # FloatingOverlayService, TrampolineActivity, ScreenCaptureService,
│                                # ShareReceiverActivity, KeyScribeTileService, RemoteConsoleActivity
├── math/                        # MathInputNormalizer, MathInkRecognizer, OnDeviceMathEngine,
│                                # MathSolverRouter, MathSolverProvider, MessyMathSolverModule
├── media/                       # DirectMediaDownloader, MediaFolderOrganizer,
│                                # MediaStickerConverter, NoteAppExporter
├── remote/                      # BluetoothHidController, HidReportEncoder, WifiLanRemoteClient,
│                                # RemoteControllerModels, RemoteInputRouter
├── scanner/                     # SmartScannerActivity, SmartCameraPane, DocumentEdgeAndFocusAnalyzer,
│                                # ScanImageProcessor, ScanMarkupAndEraserPanes, PageReviewAndEditPanes,
│                                # DocumentExportEngine, PdfSecurityAndWriter, EncryptedScanVault,
│                                # SignatureStore, SmartNamingHelper, BarcodeScannerHelper
├── text/                        # TextPredictionEngine, TextShortcutsRepository
└── ui/                          # PlaygroundScreen, MathAndScanStudioScreen, HistoryScreen,
                                 # GuideScreen, GuideShowcaseAndUpdate, SettingsScreen,
                                 # SettingsDeckPanels, SettingsSubPages, SettingsVoiceStoragePanels,
                                 # SwipeGesturesSubPage, UserDictionarySubPage, ThemeBuilderScreen
```

---

## 2. End-to-End Frontend ↔ Backend Pipelines

| Feature Flow | UI Entry Point | Bridge / Bus | Backend / Engine | Persistence |
| :--- | :--- | :--- | :--- | :--- |
| **Keyboard Typing & Prediction** | `QwertyKeyboardPanel` / `T9KeyboardPanel` | `InputController` | `TextPredictionEngine`, `TextShortcutsRepository` | DataStore + learned words |
| **Contextual Expressions** | `ContextualExpressionBar` / `ExpressionPanel` | `InputController.commitSticker` / `commitText` | `ContextualExpressionPredictor`, `ExpressionPackRepository` | Room (`expression_packs`, `recent_expressions`) |
| **Smart Clipboard Vault** | `ClipsHistoryPanel` / `ClipboardPrompter` | `ImeEventBus.ClipboardItemImported` | `ClipboardVaultRepository`, `SmartClipboardClassifier` | Room (`clipboard_items`) + app-private files |
| **ML Kit Doc Scanner (IME)** | Toolbar `SCAN` / `ScanAndClipsPanel` | `TrampolineActivity` → `ImeEventBus.ScannedTextReady` | `GmsDocumentScanning` + `DocumentOcrHelper` (Photo Picker fallback) | Room (`history_entries`, type `SCAN_OCR`) |
| **Offline Math Solver (IME)** | Toolbar `MATH` → `InkAndMathPanel` → `MathSolverImePanel` | `InputController.commitText` | `MathInkRecognizer` → `MathInputNormalizer` → `OnDeviceMathEngine` | Room (`history_entries`, type `MATH_SOLVE`) |
| **Precision Trackpad** | Toolbar `TRACKPAD` / Spacebar / Swipe gestures | `InputController.moveCursor*` / `selectWordAtCursor` | `PrecisionTrackpadMath` | DataStore (`trackpadSensitivity`) |
| **Voice Dictation (ID & EN + Packs)** | QWERTY Mic key / Toolbar `VOICE` / Swipe / Notch | `TrampolineActivity` (`RECORD_AUDIO`) → `VoicePanel` | `VoiceDictationEngine`, `VoiceLanguageManager` | DataStore (`selectedVoiceLanguages`, `activeVoiceLanguageTag`) |
| **Floating Notch HUD** | `FloatingOverlayService` / `CollapsedCornerPill` | `ImeEventBus.miniWindowState` + `RestoreKeyboardMode` | `SettingsRepository` (8 live toggles) | DataStore |
| **Wireless Laptop/TV Controller** | `TrackpadPanel` / `RemoteConsoleActivity` | `RemoteInputRouter` | `BluetoothHidController` / `WifiLanRemoteClient` | DataStore (presets & gamepad opts) |
| **In-App Versioning & Updater** | Settings Hub card / `GuideScreen` / `StorageUpdatesModelsSubPage` | `AppUpdateManager` + `FileProvider` | `UpdateCenterRepository` + GitHub Releases API | Room (`tool_versions`) + `files/updates/` |

---

## 3. Completed Milestones (Up to `v1.3.0`)

- [x] **v1.0.0** — Core IME, Material 3 theming, Room/DataStore foundation, CI scaffolding.
- [x] **v1.1.0** — Guide tab, Gboard-style Clipboard Manager, Quick Paste, Pro Scanner-to-PDF (AES-128 PDF & AES-256 Scan Vault), offline OCR script packs, Layout presets & T9, 8-deck Settings hub, BYOK Gemini key option, Vault quota hardening.
- [x] **v1.2.0** — Dynamic Island Floating Notch HUD (Nochu-inspired), calm drill-down sub-settings, directional swipe gestures, User Dictionary + Gen Z Indonesian slang, 44 Expression Packs incl. Nano Banana animated ID GIFs, Wireless Multi-Mode External Controller (Bluetooth HID + Wi-Fi LAN), community templates & wiki sync bots.
- [x] **v1.3.0 (Current)** —
  - ML Kit Document Scanner directly integrated inside the keyboard with Photo Picker fallback.
  - Context-aware emoji, emoticon & sticker prediction strip above QWERTY keys.
  - Smart clipboard history manager enhancements & quick re-insertion.
  - Offline messy-handwriting math solver (`MathInkRecognizer` + `MathInputNormalizer` + `OnDeviceMathEngine` + `MathSolverImePanel`).
  - Swipe-based precision trackpad mode (`Char/Word/Line`, Fine/Med/Fast presets, axis lock, live selection count).
  - On-device voice dictation button on QWERTY with Indonesian & English built-in + downloadable packs drawer.
  - Full-app audit remediation, unified `BuildConfig` version readout on Settings Hub + Guide + Update Center, optional Firebase CI alignment, and `v1.3.0-debug` (`versionCode 4`) APK build.

---

## 4. CI/CD, Versioning & Release Pipeline

- **Canonical version source**: root `VERSION` ↔ `app/build.gradle.kts` (`versionName`, `versionCode`), verified by `bash scripts/verify-version.sh`.
- **Debug identity**: `versionNameSuffix = "-debug"` (`1.3.0-debug`); CI names artifacts `KeyScribe-v<SemVer>-debug+ci.<run>-<sha>.apk` plus `KeyScribe-debug-latest.apk` and `build-info.txt`.
- **Firebase optionality**: Both `app/build.gradle.kts` and `.github/workflows/android-ci.yml` treat `google-services.json` / `GOOGLE_SERVICES_JSON` as optional so offline-capable debug APKs always compile cleanly, while recording Firebase configuration status in `build-info.txt`.
- **Community automation**: `.github/workflows/community-wiki-project-bot.yml` runs `scripts/bot_sync_wiki.py` and `scripts/bot_sync_project.py` (5 unit tests passing).

---

## 5. Remaining Roadmap & Open Items

1. **Offline EN↔ID Translation**: Add local translation pack integration without breaking offline-first guarantees.
2. **Encryption at Rest (`KS-007`)**: Design SQLCipher/keystore-backed encryption for Room tables & Clipboard Vault files.
3. **Firebase Security & Disclosure (`KS-008`)**: Production App Check enforcement & quota alerts when a release Firebase project is attached.
4. **TinyASR Native Integration**: Optional Rust INT4 Zipformer JNI bridge (currently spec/UI scaffold).
5. **Lectio & Lectio Web PWA Compatibility**: Align folder layout, export naming, and schema once Lectio spec is finalized.
6. **Code Hygiene Backlog**:
   - Wire or remove unused `overlayXFraction` / `overlayYFraction` preferences in `SettingsRepository.kt`.
   - Trim unreachable legacy online-only math block inside `InkAndMathPanel.kt` (delegates directly to `MathSolverImePanel`).
   - Migrate `Icons.Filled.MenuBook` → `Icons.AutoMirrored.Filled.MenuBook` in `GuideScreen.kt`.
7. **Physical-Device & Release Signing QA**: Execute real-hardware matrix across Phone/Tablet/Foldable/Laptop/Smart TV and configure protected release keystore before Play Store distribution.
