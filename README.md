# KeyScribe

KeyScribe is a native Android **Keyboard (IME)**, **Floating Desktop Notch HUD**, **Offline Messy-Handwriting Math Solver**, **Precision Trackpad**, **On-Device Voice Dictation (ID & EN + downloadable packs)**, **Wireless Bluetooth HID / Wi-Fi LAN Controller** for Laptops & Smart TVs, and **Offline-First Pro Document Scanner** built with Kotlin, Jetpack Compose, and Material 3.

> [!WARNING]
> **Public Testing Build & Full Disclosure (`v1.3.0-debug`, `versionCode 4`)**  
> KeyScribe is an **experimental testing build** created with **human-directed AI-assisted engineering (Google AI Studio / Gemini)** and verified via Gradle compilation (`assembleDebug`), `scripts/verify-version.sh`, **179 local JVM/Robolectric tests (41 suites)**, and **5 Python bot sync tests**—**not** live physical-device ADB runs. Every CI debug APK uses an ephemeral signing key (uninstall prior CI builds before updating).  
> **[Read Full Disclosure, AI Provenance & Known Limitations ->](docs/DISCLOSURE_AND_LIMITATIONS.md)**

## Quick Links for Testers

| Debug APK (`debug-latest`) | Community & Testing Hub | Documentation |
| :--- | :--- | :--- |
| [Download KeyScribe-debug-latest.apk](https://github.com/diksprmn60-netizen/KeyScribe/releases/download/debug-latest/KeyScribe-debug-latest.apk) | [GitHub Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions) | [Implementation Plan](IMPLEMENTATION_PLAN.md) · [Progress Log](PROGRESS.md) |
| [All Releases & `build-info.txt`](https://github.com/diksprmn60-netizen/KeyScribe/releases) | [Report a Bug / Device Compatibility](https://github.com/diksprmn60-netizen/KeyScribe/issues/new/choose) | [Wiki Index (Repo Source)](docs/wiki/Home.md) |
| [CI Workflow Runs](https://github.com/diksprmn60-netizen/KeyScribe/actions/workflows/android-ci.yml) | [Wiki / Discussions / Project Setup Guide](docs/GITHUB_PROJECT_SETUP.md) | [Full Disclosure & Limitations](docs/DISCLOSURE_AND_LIMITATIONS.md) |

## Version & Build Identity

- **Product version (`VERSION`)**: `1.3.0`
- **Android debug `versionName`**: `1.3.0-debug` (Gradle `versionNameSuffix`)
- **Android `versionCode`**: `4`
- **Package ID (`applicationId`)**: `com.aistudio.keyscribe.kvnqtx`
- **In-app version readout** (sourced dynamically from `BuildConfig`, never hardcoded):
  - **Settings Hub** → bottom clickable Version & Build Identity card (`v1.3.0-debug · Code 4 · debug · com.aistudio.keyscribe.kvnqtx`)
  - **Guide** → hero version pill + About / Version card with live update check
  - **Settings → Storage & Updates → Versions & Updates** → per-module registry (`app_core`, Room schema, 44 Expression Packs, Offline Math Solver, ML Kit OCR, ML Kit Doc Scanner, Digital Ink, On-Device Speech ID/EN + Packs, optional Gemini AI)
- **Local debug APK**: `app/build/outputs/apk/debug/app-debug.apk` (`133 MB`)
- **CI artifact naming**: `KeyScribe-v1.3.0-debug+ci.<run>-<sha>.apk` + `build-info.txt`

---

## Animated Feature Demos *(Illustrative GIF Showcases)*

*Notice: These looping GIFs were synthesized from Nano Banana (Gemini) UI concept frames and stitched with FFmpeg to illustrate KeyScribe's flagship flows. Community physical-device captures are welcomed in [GitHub Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions)!*

| Desktop Notch HUD & Live Telemetry | Wireless Multi-Mode Controller (Bluetooth HID & LAN) | Pro Scanner, Clipboard & 44 Expression Packs |
| :---: | :---: | :---: |
| ![Desktop Notch HUD Animated Demo](src/assets/images/demo_desktop_notch.gif) | ![Wireless Controller Animated Demo](src/assets/images/demo_wireless_controller.gif) | ![Scanner, Clipboard & Nano Banana Packs Demo](src/assets/images/demo_scanner_packs.gif) |
| Pull-off & flingable camera-cutout HUD with `Actions`, `Toggles`, and `Status` tabs | Trackpad, Numpad, Smart TV D-Pad, Dual-Stick Joypad & Keyboard across Laptop/TV presets | ML Kit OCR perspective crop, Pinned/Recent Clipboard grid, and Indonesian Nano Banana GIF packs |

---

## Phone & Tablet Showcase Screenshots *(Illustrative Renders)*

### Phone vs. Tablet Adaptive Layouts (`>= 600.dp` Split View & Navigation Rail)

| Phone Portrait (Notch HUD + Stickers + Keyboard) | Tablet Landscape (Wireless Remote Studio Split View) |
| :---: | :---: |
| ![KeyScribe Phone Notch HUD & Keyboard](src/assets/images/phone_notch_keyboard.jpg) | ![KeyScribe Tablet Wireless Remote Studio](src/assets/images/tablet_remote_studio.jpg) |

| Tablet Landscape (3-Column Settings & Pro Scanner-to-PDF) | Dynamic Island, Stickers, Scanner & Sub-Settings |
| :---: | :---: |
| ![KeyScribe Tablet Scanner & Settings Deck](src/assets/images/tablet_scanner_decks.jpg) | ![Dynamic Island Overlay](src/assets/images/screenshot_dynamic_island_1798857871354.jpg) |

<details>
<summary>View additional feature screenshots (Keyboard Stickers, Scanner Math & Settings Sub-Pages)</summary>

| Keyboard & Indonesian Nano Banana GIF Stickers | Smart Scanner & Math Solver | Calm Settings Sub-Pages |
| :---: | :---: | :---: |
| ![KeyScribe Keyboard & Stickers](src/assets/images/screenshot_keyboard_stickers_1798857873520.jpg) | ![KeyScribe Scanner & Math Solver](src/assets/images/screenshot_scanner_math_1798857873688.jpg) | ![KeyScribe Settings & Sub-Pages](src/assets/images/screenshot_settings_subpages_1798857873625.jpg) |

</details>

---

## Implemented Features

### 1. Offline Messy-Handwriting Math Solver (Inside Keyboard)
- **On-Device Engine (`OnDeviceMathEngine` + `MathInkRecognizer` + `MathInputNormalizer`)**: Normalizes messy brackets (`[]`/`{}`), Unicode operators (`∗`/`✕`/`✖`/`∶`/`⁄`/`∛`), OCR lookalikes (`O/S/Z/B` → `0/5/2/8` in math context), double operators (`++`/`--`/`**`), and trailing `=`/`?`.
- **Ranked Candidate Solving (`MathSolverImePanel`)**: Evaluates ranked Digital Ink candidates completely offline with an **Offline** status badge, quick symbol bar, **Type** fallback when ink packs are not downloaded, and one-tap **Insert Eq / Ans / Eq = Ans**.

### 2. Swipe-Based Precision Trackpad Mode
- **Adaptive Cursor & Selection (`TrackpadPanel` + `PrecisionTrackpadMath`)**: Velocity-aware acceleration, soft horizontal/vertical axis lock, remainder-preserving step accumulation, visual axis-lock rail & fading swipe trail canvas, and live selected character count pill.
- **Granularity & Presets**: Local IME bar with **Char / Word / Line** modes and **Fine / Med / Fast** sensitivity presets persisted to `SettingsRepository`, plus **Line Start / Select / Select Word / Line End / Delete** actions.
- **Unified Across Keyboard**: Both Spacebar slide-trackpad and directional swipe gestures (`CURSOR_WORD_LEFT` / `CURSOR_WORD_RIGHT`) now share precision word/step control.

### 3. On-Device Voice Dictation (ID & EN Built-In + Downloadable Packs)
- **Direct QWERTY Mic Key**: Dedicated microphone button on the QWERTY bottom row (hidden in password fields) that opens Voice Mode and auto-starts listening; swipe-to-voice and Notch quick voice now auto-start consistently too.
- **Bilingual Core (`id-ID` & `en-US`) + Expandable `+ Lang` Drawer**: Indonesian and English are core defaults with bilingual spoken commands (`baris baru`/`ganti baris`, `hapus kata`, `hapus baris`/`bersihkan baris`, `kirim`, `titik`, `koma`, `tanda tanya`), while additional languages download individually on demand.

### 4. ML Kit Document Scanner Inside Keyboard & Pro Scanner-to-PDF
- **In-Keyboard Document Scanner (`TrampolineActivity` + `ScanAndClipsPanel`)**: Launches Google Play Services ML Kit Document Scanner straight from the keyboard toolbar (with Photo Picker fallback when Play Services is absent), extracts text via `DocumentOcrHelper`, and streams results back into the active editor via `ImeEventBus`.
- **Full Studio Suite**: Edge detection, 4-corner perspective crop, curved page de-warp, shadow removal, **Magic Eraser** brush, Pen/Highlighter, **permanent Redaction Box**, **Drawable Signature Stamp**, watermark-free **PDF/DOCX/TXT/JPG** export, **AES-128-CBC** password-locked searchable PDFs, and optional **AES-256-GCM** encrypted Scan Vault.

### 5. Context-Aware Emoji, Emoticon & Sticker Predictions + 44 Packs
- **Live Contextual Strip (`ContextualExpressionPredictor`)**: Suggests relevant emojis, kaomoji/emoticons, and stickers above QWERTY keys based on the user's current and previous words (disabled in password/incognito fields), falling back gracefully to recent expressions.
- **44 Offline Expression Packs**: **13 Emoji**, **18 Sticker** (static PNG & looping GIF89a), and **13 Emoticon** packs—including Indonesian Nano Banana animated GIF packs (**Kantoran ID GIF**, **Anak Kuliahan GIF**, **Budak Korporat GIF**, and **Pengangguran GIF**).

### 6. Smart Clipboard History Manager & Quick Paste
- **Gboard-Style Vault (`ClipsHistoryPanel` + `ClipboardVaultRepository`)**: Automatic text-history capture with ON/OFF toggle, separate `Pinned` and `Recent` 2-column snippet grids, live search, Clear Unpinned confirmation, Delete with Undo, deduplication, quota enforcement, password/incognito suppression, **Quick Paste** prompter strip, and bulk export to note apps.

### 7. Floating Desktop Notch HUD & Dynamic Island
- **Pull-Off & Fling Physics**: Camera-cutout notch pill with spring/fling drag physics, live audio waveform, and fallback in-app controls when `SYSTEM_ALERT_WINDOW` is disabled.
- **3-Tab Notch HUD (`Actions` / `Toggles` / `Status`)**: Live telemetry strip (`Offline`/`Firebase AI`/`BYOK Key`, hardware input state, privacy badge, `Layout · Style`) plus 8 live switches synced to `SettingsRepository`.

### 8. Wireless Multi-Mode External Controller (Laptop & Smart TV)
- **Unified 5-Mode Switcher + Adaptive Tablet Split View (`>= 600.dp`)**: **Trackpad / Mouse**, **Numpad**, **Smart TV D-Pad + Media Keys**, **Dual-Stick Gamepad (Joypad)**, and **Compact Keyboard** over **Bluetooth HID** (`BluetoothHidDevice`) and **Wi-Fi LAN** (`NsdManager` + UDP/TCP + copyable Python receiver script).

### 9. Personalization, Calm Settings & Optional Online AI
- **8 Deck-Based Settings + Calm Sub-Pages**: `Setup & Privacy`, `Layout & Style`, `Themes & Width`, `Typing & AI`, `Haptics`, `Toolbar & Packs`, `Voice & Mini`, and `Storage & Updates`.
- **Optional Online AI**: Offline by default; supports optional **Firebase AI Logic** (with Google Sign-In via Credential Manager & App Check) or a local **BYOK Gemini API key**. *(Offline EN↔ID translation and Lectio schema alignment remain roadmap items.)*

---

## Full Disclosure Summary (How It Was Made & Key Limitations)

| Topic | Summary |
| :--- | :--- |
| **Development Provenance** | Built via human-directed AI-assisted development in **Google AI Studio (Gemini models)** with Kotlin, Jetpack Compose, Material 3, Room, DataStore, ML Kit, Firebase AI Logic, and Android Bluetooth/NSD APIs. |
| **Media Provenance** | Showcase renders & GIF animations were generated with **Nano Banana** and stitched with **FFmpeg**; they illustrate intended UI/UX rather than real hardware `adb screencap` captures. |
| **Verification Scope** | Passed `scripts/verify-version.sh`, Gradle `:app:assembleDebug` (`v1.3.0-debug`, `versionCode 4`), **179 unit & Robolectric (SDK 35) tests across 41 suites**, and **5 Python bot sync tests**. **Zero** physical-device, Smart TV, CameraX, or live emulator QA runs occurred inside the cloud sandbox. |
| **Install & Signing Caveat** | CI signs with an ephemeral disposable `debug.keystore` per run—**uninstall earlier CI debug APKs** before installing a newer build. |
| **Hardware & Security Caveats** | `BluetoothHidDevice` varies by OEM ROM & Smart TV model; Wi-Fi LAN JSON sockets are unencrypted on your local subnet; Room/Clipboard DBs use Android sandbox protection rather than app-level DB encryption (`KS-007`). |

See **[docs/DISCLOSURE_AND_LIMITATIONS.md](docs/DISCLOSURE_AND_LIMITATIONS.md)** for the full breakdown.

---

## Local Verification & Project Docs

```bash
bash scripts/verify-version.sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
python3 -m unittest scripts/test_bot_sync.py
```

- [Implementation Plan](IMPLEMENTATION_PLAN.md) · [Progress Log](PROGRESS.md) · [Changelog](CHANGELOG.md)
- [Full Disclosure & Known Limitations](docs/DISCLOSURE_AND_LIMITATIONS.md) · [Versioning Policy](docs/VERSIONING.md)
- [Build Instructions](docs/BUILDING.md) · [Development Workflow](docs/DEVELOPMENT_WORKFLOW.md) · [Static Audit Register](docs/AUDIT_REMEDIATION_REGISTER.md)
- [GitHub Discussions, Project & Wiki Setup](docs/GITHUB_PROJECT_SETUP.md) · [Scanner Plan](docs/SCANNER_IMPLEMENTATION_PLAN.md) · [Math Solver Design](docs/MATH_SOLVER_DESIGN.md)

## Credits & Attribution

- **Dynamic Island & Pull-Off Notch Concept**: Inspired by **Nochu** ([nochu.app](https://nochu.app/) · [r/windowsapps post](https://www.reddit.com/r/windowsapps/comments/1yuhb02/i_made_a_notch_for_windows_you_can_pull_off_fling/) · [r/SideProject post](https://www.reddit.com/r/SideProject/s/9Qznu84riw)) by [**u/Abster2970**](https://www.reddit.com/user/Abster2970/).
