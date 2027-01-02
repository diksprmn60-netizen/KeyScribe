# Testing Matrix & Community Feedback Guide

Help validate KeyScribe across real hardware! Because the app is compiled and unit-tested inside a headless cloud container without physical ADB access, community device logs are vital.

## Priority Test Matrix

| Area | What to Test | Where to Report |
| :--- | :--- | :--- |
| **Keyboard & IME** | Enable IME, type across chat/browser/terminal/password fields, test swipe-left delete word & swipe-down collapse | [Bug Report](https://github.com/diksprmn60-netizen/KeyScribe/issues/new?template=bug_report.yml) / [Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions) |
| **Desktop Notch HUD** | Grant Overlay permission, pull/drag notch off camera cutout, toggle Actions/Toggles/Status tabs | [Compatibility Report](https://github.com/diksprmn60-netizen/KeyScribe/issues/new?template=device_compatibility_report.yml) |
| **Tablet Adaptive UI** | Test `>= 600.dp` landscape Navigation Rail, 3-column Settings Hub, split keyboard, and Remote Studio | [Compatibility Report](https://github.com/diksprmn60-netizen/KeyScribe/issues/new?template=device_compatibility_report.yml) |
| **Bluetooth HID Remote** | Pair phone/tablet with Windows, macOS, Linux, or Android TV; verify Trackpad/Numpad/D-Pad/Joypad | [Compatibility Report](https://github.com/diksprmn60-netizen/KeyScribe/issues/new?template=device_compatibility_report.yml) |
| **Wi-Fi LAN Remote** | Run companion Python receiver script on PC and test NsdManager auto-discovery & latency | [Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions) |
| **Scanner & OCR** | Scan angled paper, test Redaction Box pixel + text stripping, test AES password PDF export | [Bug Report](https://github.com/diksprmn60-netizen/KeyScribe/issues/new?template=bug_report.yml) |

## Real Device Captures Welcome

If you test on a physical phone, foldable, tablet, or Smart TV, please post real screenshots or short screen recordings inside **GitHub Discussions** (`Hardware Compatibility`) so we can replace illustrative concept renders with verified hardware captures!
