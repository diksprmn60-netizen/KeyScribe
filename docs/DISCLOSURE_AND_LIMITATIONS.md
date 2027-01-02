# KeyScribe — Full Disclosure, Provenance & Known Limitations

> **Experimental Testing Release Notice (`v1.4.0-debug`, `versionCode 5`)**  
> KeyScribe is an **experimental, pre-release Android test build** published for community testing and feedback on [`diksprmn60-netizen/KeyScribe`](https://github.com/diksprmn60-netizen/KeyScribe). It is **not** a Google Play production release and has **not** completed physical-device QA across all hardware configurations.

---

## 1. How KeyScribe Was Made (AI-Assisted Development Disclosure)

Transparency matters for open testing. Here is exactly how this project and its showcase assets were created:

| Layer | How It Was Built |
| :--- | :--- |
| **Engineering Workflow** | Built via **human-directed AI-assisted software engineering** in **Google AI Studio** powered by **Gemini models**, combined with user architectural requirements, feature scoping, CI debugging, and manual GitHub workflow decisions. |
| **Android & UI Stack** | Native Kotlin + **Jetpack Compose** + **Material Design 3** (`minSdk 24`, `compileSdk 37`, `targetSdk 37`, Java 11 bytecode). Adaptive layouts for phones, foldables, and tablets (`>= 600.dp` Navigation Rail & split panes). |
| **Local Persistence** | **Room SQLite** (KSP), **DataStore Preferences**, and app-private file storage with `android:allowBackup="false"`. |
| **On-Device Vision & Text** | **CameraX** + **Google ML Kit** (`text-recognition` Latin + Chinese/Japanese/Korean/Devanagari optional modules, `digital-ink`, `barcode-scanning`, `document-scanner`). |
| **Optional Cloud AI** | **Firebase AI Logic** (`firebase-ai`), **Firebase Auth** + **Jetpack Credential Manager** (`googleid`), **Firebase App Check**, plus an optional local **BYOK Gemini API key** path. |
| **Wireless Remote Hardware** | Native Android **`BluetoothHidDevice`** composite HID report encoder (Mouse + Keyboard/Numpad + Consumer TV Media + Dual-Stick Gamepad) and **`NsdManager`** Wi-Fi LAN client + local Python companion receiver script. |
| **Showcase Media & Stickers** | Expression GIF packs (including Indonesian Nano Banana packs), Phone/Tablet showcase renders (`phone_notch_keyboard.jpg`, `tablet_remote_studio.jpg`, `tablet_scanner_decks.jpg`), and looping feature GIFs (`demo_desktop_notch.gif`, `demo_wireless_controller.gif`, `demo_scanner_packs.gif`) were generated using **Nano Banana (Gemini image generation)** and stitched/quantized with **FFmpeg** (`xfade`, `palettegen`, `paletteuse`). |

> **Important Visual Asset Disclosure:**  
> The new Phone/Tablet renders and animated feature GIFs in `src/assets/images/` are **illustrative UI concept renders and synthesized feature animations**, not direct `adb screencap` / screen-recording captures from a physical device. Physical tester screenshots and screen recordings from real phones, tablets, and TVs are actively requested in **GitHub Discussions**.

---

## 2. Verification Reality: What Was Tested vs. Unverified

Because KeyScribe is built inside a cloud build container without direct ADB or live emulator access:

### Verified Automated Checks
- **Gradle Debug Compilation (`compile_applet`)**: Passes cleanly for `com.aistudio.keyscribe.kvnqtx` (`v1.4.0-debug`, `versionCode 5`).
- **Version Integrity (`scripts/verify-version.sh`)**: Confirms root `VERSION` (`1.4.0`) matches `app/build.gradle.kts`.
- **Unit & Robolectric JVM Tests (`:app:testDebugUnitTest`)**: **194 unit & Robolectric (SDK 35) tests across 44 suites passing** covering offline EN↔ID translation, vault AES-GCM encryption & `.ksb` backups, quick text macros, offline math solving, precision trackpad math, bilingual ID/EN voice dictation, doc scanner bridge, contextual expressions, predictions, swipe gestures, user dictionary, clipboard quota/privacy policy, PDF security/export, Desktop Notch HUD, and HID/LAN remote packet encoding.

### Unverified on Real Hardware (Needs Community Testers)
- **Live IME Lifecycle (`InputMethodService`)**: Cursor positioning, host-app inset negotiation (WhatsApp, Chrome, Notion, Termux, password fields), and keyboard resize ergonomics on real touchscreens.
- **Floating Desktop Notch Overlay (`SYSTEM_ALERT_WINDOW`)**: Camera-cutout coordinates, pull-off/fling spring physics, and OEM overlay restrictions across Samsung OneUI, Xiaomi HyperOS, OPPO ColorOS, Vivo FuntouchOS, and Pixel Android.
- **Bluetooth HID & Wi-Fi LAN Controller**: Actual Bluetooth pairing stability, input latency, analog thumbstick deadzones, and Smart TV media-key acceptance across Windows 11, macOS, Linux, Android TV/Google TV, Samsung Tizen, and LG webOS.
- **CameraX & ML Kit Play Services**: Live document corner detection, glare/shadow cleanup, Play Services dynamic script module downloads, and Digital Ink gesture recognition.
- **Firebase Sign-In & AI Logic**: End-to-end Google Credential Manager sign-in and Firebase App Check enforcement on signed hardware builds with a provisioned Firebase project.

---

## 3. Known Technical, Hardware & Security Limitations

1. **Ephemeral CI Debug Signing Key (`debug.keystore`)**
   - Every GitHub Actions CI run generates a brand-new disposable `debug.keystore`.
   - **Impact on testers:** Updating to a newer `KeyScribe-debug-latest.apk` fails with an Android signature conflict (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) unless you **uninstall the previous CI debug build first**.
2. **Bluetooth HID Profile (`BluetoothHidDevice`) OEM Variability**
   - Android requires Bluetooth permissions (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE` on Android 12+) and OEM firmware support for the Bluetooth HID Device profile.
   - Some budget phones or heavily customized ROMs silently fail HID registration, and many proprietary Smart TVs refuse generic third-party Bluetooth gamepads/keyboards.
3. **Wi-Fi LAN Mode Security & Receiver Requirement**
   - Wi-Fi LAN mode sends mouse, keyboard, D-Pad, and gamepad JSON frames over local UDP/TCP sockets **without TLS encryption**. Only use Wi-Fi LAN control on trusted private home or studio networks.
   - Desktop/Laptop Wi-Fi LAN targets require running the **Python receiver script** (copyable directly inside KeyScribe's Remote Host Sheet) on the target computer.
4. **Encryption-at-Rest Scope**
   - Exported PDFs support **AES-128-CBC** password encryption, and the Scan Vault supports optional **AES-256-GCM** encrypted storage.
   - However, general **Room SQLite tables and Clipboard Vault files** are protected by Android's app sandbox (`allowBackup="false"`) and are **not** individually application-layer encrypted yet (tracked as `KS-007` in `docs/AUDIT_REMEDIATION_REGISTER.md`).
5. **Offline Math Solver & Offline Translation Status**
   - Offline Latin print OCR, Play Services regional OCR packs, Digital Ink handwriting models, **offline messy-handwriting math solving** (`OnDeviceMathEngine` + `MathSolverImePanel`), QR/barcode scanning, redaction, signature stamping, and searchable PDFs are implemented.
   - **Offline EN↔ID translation** remains a roadmap item (`docs/SCANNER_IMPLEMENTATION_PLAN.md`).
6. **Optional Cloud AI Data Flow**
   - KeyScribe defaults to **Offline** mode. If a user enables **Firebase AI Logic** or inputs a personal **BYOK Gemini API key**, prompts and selected image/text snippets are transmitted directly from the Android client to Google Gemini endpoints. Never paste sensitive passwords or secrets into online AI actions.
7. **System Permissions Sensitivity**
   - Permissions requested (`CAMERA`, `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `BLUETOOTH_*`, `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_WIFI_MULTICAST_STATE`) map directly to scanner, voice input, floating notch, and wireless controller features. Always review Android's runtime permission dialogs before granting access.

---

## 4. Credits & Inspiration

- **Desktop Pull-Off Notch HUD Concept**: Inspired by [**Nochu**](https://nochu.app/) created by [**u/Abster2970**](https://www.reddit.com/user/Abster2970/) ([r/windowsapps thread](https://www.reddit.com/r/windowsapps/comments/1yuhb02/i_made_a_notch_for_windows_you_can_pull_off_fling/) · [r/SideProject thread](https://www.reddit.com/r/SideProject/s/9Qznu84riw)).
- **Audit Baseline**: See [Static Audit & Remediation Register](AUDIT_REMEDIATION_REGISTER.md) for engineering finding IDs (`KS-001` through `KS-017`).
