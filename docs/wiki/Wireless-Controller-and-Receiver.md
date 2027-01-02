# Wireless Multi-Mode External Controller (Bluetooth HID & Wi-Fi LAN)

![Wireless Controller Animated Demo](https://raw.githubusercontent.com/diksprmn60-netizen/KeyScribe/main/src/assets/images/demo_wireless_controller.gif)
*(Illustrative feature animation generated from Nano Banana concept frames & FFmpeg)*

Turn your Android phone or tablet into a wireless **Trackpad / Mouse**, **Numpad**, **Smart TV D-Pad + Media Remote**, **Dual-Stick Gamepad (Joypad)**, or **Compact External Keyboard** for your Laptop or Smart TV.

## Supported Modes (Unified Switcher + Tablet Split View)

On phones, switch cleanly between all 5 modes (`Trackpad`, `Numpad`, `D-Pad`, `Joypad`, `Keyboard`) inside either the Keyboard Trackpad panel or full-screen **Remote Console**. On tablets (`>= 600.dp`), KeyScribe switches to a split-pane Remote Studio pairing the Trackpad alongside companion controls.

1. **Trackpad / Mouse**: Multi-touch cursor movement, tap-to-click, two-finger scroll/right-click, and dedicated Left/Right/Middle click bars.
2. **Numpad**: Calculator/spreadsheet layout with `NumLock`, math operators, `Tab`, and `Enter`.
3. **Smart TV D-Pad & Media Keys**: Circular D-Pad (`Up/Down/Left/Right/OK`), `Back`, `Home`, `Play/Pause`, `Next/Prev`, `Mute`, and `Vol +/-`.
4. **Dual-Stick Joypad**: Left & Right virtual analog thumbsticks, triggers (`L1/R1/L2/R2`), D-Pad, `ABXY` face buttons (with configurable A/B swap & right-Y inversion), and `Start/Select`.
5. **Keyboard**: Compact wireless QWERTY + modifier shortcuts (`Ctrl`, `Alt`, `Esc`, `Meta`, arrows).

## Connection Transports

### Option A: Bluetooth HID (`BluetoothHidDevice`)
- Registers a composite HID descriptor directly from Android (Report ID 1 Mouse, ID 2 Keyboard/Numpad, ID 3 Consumer Control Media Keys, ID 4 Dual-Stick Gamepad).
- Requires granting Bluetooth Nearby Devices permissions (`BLUETOOTH_CONNECT`, `SCAN`, `ADVERTISE` on Android 12+).
- Save presets such as **`Work Laptop`** and **`Living Room TV`** in the Remote Host sheet.

### Option B: Wi-Fi LAN (`NsdManager` + UDP/TCP)
- Discovers local receivers via mDNS (`NsdManager`) or direct LAN IP/port entry.
- Sends low-latency JSON HID events over local Wi-Fi—ideal when a laptop or Smart TV rejects generic Bluetooth HID pairing.
- **Python Companion Receiver**: Open KeyScribe's **Remote Host Sheet**, tap **Copy Python Receiver Script**, save it on your laptop, and run it in Python 3 so your computer immediately receives Trackpad, Keyboard, Media, and Numpad input over Wi-Fi.
- **Security Note**: Wi-Fi LAN packets are unencrypted JSON on your local subnet—only use on trusted private Wi-Fi networks.
