# KeyScribe

KeyScribe is a native Android **Keyboard (IME)**, **Floating Desktop Notch HUD**, **Wireless Bluetooth HID / Wi-Fi LAN Controller** for Laptops & Smart TVs, and **Offline-First Pro Document Scanner** built with Kotlin, Jetpack Compose, and Material 3.

> [!WARNING]
> **Public Testing Build & Full Disclosure (`v1.2.0-debug`)**  
> KeyScribe is an **experimental testing build** created with **human-directed AI-assisted engineering (Google AI Studio / Gemini)** and verified via Gradle compilation and 141 local JVM/Robolectric tests—**not** live physical-device ADB runs. Every CI debug APK uses an ephemeral signing key (uninstall prior CI builds before updating).  
> **[Read Full Disclosure, AI Provenance & Known Limitations ->](docs/DISCLOSURE_AND_LIMITATIONS.md)**

## Quick Links for Testers

| Debug APK (`debug-latest`) | Community & Testing Hub | Documentation |
| :--- | :--- | :--- |
| [Download KeyScribe-debug-latest.apk](https://github.com/diksprmn60-netizen/KeyScribe/releases/download/debug-latest/KeyScribe-debug-latest.apk) | [GitHub Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions) | [Wiki Index (Repo Source)](docs/wiki/Home.md) |
| [All Releases & `build-info.txt`](https://github.com/diksprmn60-netizen/KeyScribe/releases) | [Report a Bug / Device Compatibility](https://github.com/diksprmn60-netizen/KeyScribe/issues/new/choose) | [Full Disclosure & Limitations](docs/DISCLOSURE_AND_LIMITATIONS.md) |
| [CI Workflow Runs](https://github.com/diksprmn60-netizen/KeyScribe/actions/workflows/android-ci.yml) | [Wiki / Discussions / Project Setup Guide](docs/GITHUB_PROJECT_SETUP.md) | [Static Audit Register](docs/AUDIT_REMEDIATION_REGISTER.md) |

- **Product version (`VERSION`)**: `1.2.0` · **Android `versionName`**: `1.2.0-debug` · **`versionCode`**: `3` · **Package ID**: `com.aistudio.keyscribe.kvnqtx`
- **CI artifact naming**: `KeyScribe-v1.2.0-debug+ci.<run>-<sha>.apk` + `build-info.txt`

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

### 1. Floating Desktop Notch HUD & Dynamic Island
- **Pull-Off & Fling Physics**: Camera-cutout notch pill with spring/fling drag physics, live audio waveform, and fallback in-app controls when `SYSTEM_ALERT_WINDOW` is disabled.
- **3-Tab Notch HUD (`Actions` / `Toggles` / `Status`)**:
  - **Live Telemetry Strip**: Shows active AI mode (`Offline` / `Firebase AI` / `BYOK Key`), hardware input state (`Touch` / `HW Keyboard` / `Ext Mouse` / `KB + Mouse`), privacy state (`Incognito` / `Clips ON` / `Clips OFF`), and current `Layout · Style`.
  - **8 Live Settings Toggles**: Toggle Clipboard auto-save, Incognito mode, Online AI, Haptics, Notch lock, Swipe gestures, Quick Paste, and Mini Pill directly from the notch or mini window HUD.

### 2. Wireless Multi-Mode External Controller (Laptop & Smart TV)
- **Unified 5-Mode Switcher + Adaptive Tablet Split View (`>= 600.dp`)**: Turn your phone or tablet into an external **Trackpad / Mouse**, **Numpad**, **Smart TV D-Pad + Media Keys**, **Dual-Stick Gamepad (Joypad)** (with A/B swap & right-Y inversion), or **Compact Keyboard**—inside either the Keyboard Trackpad drawer or the edge-to-edge **Remote Console**.
- **Dual Transport (Bluetooth HID + Wi-Fi LAN)**:
  - **Bluetooth HID (`BluetoothHidDevice`)**: Composite HID descriptor supporting Mouse (Report ID 1), Keyboard/Numpad (ID 2), Consumer Control TV Media (ID 3), and Dual-Stick Gamepad (ID 4).
  - **Wi-Fi LAN (`NsdManager` + UDP/TCP)**: Zero-pairing LAN fallback with one-tap **Copy Python Receiver Script** inside KeyScribe's Remote Host sheet for instant Desktop/Laptop testing.
- **Device Presets**: Pre-configured **`Work Laptop`** and **`Living Room TV`** profiles with quick connection shortcuts.

### 3. Keyboard, Personalization & 44 Expression Packs
- **Deck-Based Settings & Calm Sub-Settings**: 8 focused setup decks (`Setup & Privacy`, `Layout & Style`, `Themes & Width`, `Typing & AI`, `Haptics`, `Toolbar & Packs`, `Voice & Mini`, `Storage & Updates`) with dedicated drill-down sub-pages.
- **Custom Directional Swipe Gestures & User Dictionary**: Configurable per-direction gestures, Backspace slide-to-delete-word, Shortcut Words / Auto-Correction CRUD, and **Gen Z Indo Kekinian** slang & bilingual EN/ID predictions.
- **44 Offline Expression Packs**: **13 Emoji**, **18 Sticker** (static PNG & looping GIF89a), and **13 Emoticon** packs—featuring Indonesian Nano Banana animated GIF packs (**Kantoran ID GIF**, **Anak Kuliahan GIF**, **Budak Korporat GIF**, and **Pengangguran GIF**).
- **Layout Presets, T9 & Clipboard Manager**: Google, Samsung, iOS, Fleksy, and **T9 nine-key** presets; Large Thumb resize; **Quick Paste** prompter strip; and Gboard-style Pinned/Recent 2-column Clipboard Vault with password/incognito suppression and bulk export.

### 4. Pro Scanner-to-PDF, Offline ML Kit OCR & Optional Gemini AI
- **Capture, Markup & Redaction**: Edge detection, 4-corner perspective crop, curved page de-warp, shadow removal, **Magic Eraser** brush, Pen/Highlighter, **permanent Redaction Box** (strips pixels and intersecting OCR text), and **Drawable Signature Stamp**.
- **Offline OCR & Export**: Built-in Latin print OCR + downloadable Play Services script packs (Chinese, Japanese, Korean, Devanagari) + Digital Ink handwriting packs; watermark-free export to **PDF, DOCX, TXT, and JPG**; **AES-128-CBC** password-locked searchable PDFs; and optional **AES-256-GCM** encrypted Scan Vault.
- **Optional Online AI**: Offline by default; supports optional **Firebase AI Logic** (with Google Sign-In via Credential Manager & App Check) or a local **BYOK Gemini API key**. *(Offline EN↔ID translation and integrated CAS Math Solver remain roadmap items.)*

---

## Full Disclosure Summary (How It Was Made & Key Limitations)

| Topic | Summary |
| :--- | :--- |
| **Development Provenance** | Built via human-directed AI-assisted development in **Google AI Studio (Gemini models)** with Kotlin, Jetpack Compose, Material 3, Room, DataStore, ML Kit, Firebase AI Logic, and Android Bluetooth/NSD APIs. |
| **Media Provenance** | Showcase renders & GIF animations were generated with **Nano Banana** and stitched with **FFmpeg**; they illustrate intended UI/UX rather than real hardware `adb screencap` captures. |
| **Verification Scope** | Passed Gradle `assembleDebug`, `scripts/verify-version.sh`, and **141 unit & Robolectric (SDK 35) tests**. **Zero** physical-device, Smart TV, CameraX, or live emulator QA runs occurred inside the cloud sandbox. |
| **Install & Signing Caveat** | CI signs with an ephemeral disposable `debug.keystore` per run—**uninstall earlier CI debug APKs** before installing a newer build. |
| **Hardware & Security Caveats** | `BluetoothHidDevice` varies by OEM ROM & Smart TV model; Wi-Fi LAN JSON sockets are unencrypted on your local subnet; Room/Clipboard DBs use Android sandbox protection rather than app-level DB encryption. |

See **[docs/DISCLOSURE_AND_LIMITATIONS.md](docs/DISCLOSURE_AND_LIMITATIONS.md)** for the full breakdown.

---

## GitHub Discussions, Project & Wiki Setup (Repo Maintainer)

All community files are committed in this repository (`.github/ISSUE_TEMPLATE/`, `.github/DISCUSSION_TEMPLATE/`, and `docs/wiki/`). To activate Discussions, link the **`KeyScribe Public Testing`** Project board, and publish the Wiki pages to `KeyScribe.wiki.git` after pushing:

```bash
bash scripts/setup-github-community.sh
```

Or follow the quick step-by-step GitHub Web UI checklist in **[docs/GITHUB_PROJECT_SETUP.md](docs/GITHUB_PROJECT_SETUP.md)**.

---

## Credits & Attribution

- **Dynamic Island & Pull-Off Notch Concept**: Inspired by **Nochu** ([nochu.app](https://nochu.app/) · [r/windowsapps post](https://www.reddit.com/r/windowsapps/comments/1yuhb02/i_made_a_notch_for_windows_you_can_pull_off_fling/) · [r/SideProject post](https://www.reddit.com/r/SideProject/s/9Qznu84riw)) by [**u/Abster2970**](https://www.reddit.com/user/Abster2970/).

## Local Verification & Project Docs

```bash
bash scripts/verify-version.sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

- [Full Disclosure & Known Limitations](docs/DISCLOSURE_AND_LIMITATIONS.md)
- [GitHub Discussions, Project & Wiki Setup](docs/GITHUB_PROJECT_SETUP.md)
- [Build instructions](docs/BUILDING.md) · [Development workflow](docs/DEVELOPMENT_WORKFLOW.md) · [Versioning policy](docs/VERSIONING.md) · [Changelog](CHANGELOG.md)
- [Static audit & remediation register](docs/AUDIT_REMEDIATION_REGISTER.md) · [Scanner plan](docs/SCANNER_IMPLEMENTATION_PLAN.md) · [Math Solver design](docs/MATH_SOLVER_DESIGN.md)
