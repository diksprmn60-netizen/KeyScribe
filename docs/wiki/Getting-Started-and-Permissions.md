# Getting Started & Permissions

## 1. Installing the Debug APK

1. Download **`KeyScribe-debug-latest.apk`** from the [`debug-latest` GitHub Release](https://github.com/diksprmn60-netizen/KeyScribe/releases/tag/debug-latest).
2. **Important Ephemeral Key Rule**: Each CI workflow run signs the APK with a newly generated disposable debug key. If you already have an older CI build installed (`com.aistudio.keyscribe.kvnqtx`), **uninstall it before installing the new APK** to prevent Android signature mismatch errors.
3. Allow **Install unknown apps** for your browser or file manager when prompted.

## 2. Enabling KeyScribe as Your Keyboard (IME)

1. Launch **KeyScribe** -> **Settings -> Setup & Privacy**.
2. Tap **Enable KeyScribe in System Settings** and toggle KeyScribe on.
3. Tap **Switch Input Method** and select **KeyScribe**.
4. Review the **Privacy & Online AI** controls (`Offline` by default; `Firebase AI` or `BYOK Gemini Key` are strictly opt-in).

## 3. Optional Runtime Permissions (Least-Privilege)

KeyScribe only requests permissions tied to optional features:

| Permission | Feature | Behavior if Denied |
| :--- | :--- | :--- |
| **Display over other apps (`SYSTEM_ALERT_WINDOW`)** | Floating **Dynamic Island / Desktop Notch HUD** over third-party apps | Falls back cleanly to in-app Notch & keyboard header controls |
| **Nearby Devices / Bluetooth (`BLUETOOTH_CONNECT`, `SCAN`, `ADVERTISE`)** | **Bluetooth HID** laptop & Smart TV wireless controller | Wi-Fi LAN remote mode and all local IME/Scanner features keep working |
| **Camera (`CAMERA`)** | **Pro Scanner-to-PDF** live document capture | Gallery / Photo Picker image import remains usable |
| **Microphone (`RECORD_AUDIO`)** | Voice typing waveform & voice dictation | Touch typing and all offline tools remain active |
| **Notifications (`POST_NOTIFICATIONS`)** | Persistent overlay foreground service status | Required on Android 13+ when running the floating HUD service |
