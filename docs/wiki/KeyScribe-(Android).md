# KeyScribe (Android)

> **Public Testing Build (`v1.4.0-debug`, `versionCode 5`) — Experimental Status**  
> An offline-first Android keyboard (IME), quick text macros engine, messy-handwriting math solver, precision swipe trackpad, bilingual ID/EN voice dictation keyboard, ML Kit document scanner, floating Desktop Notch HUD, and Bluetooth HID / Wi-Fi LAN wireless controller built with Kotlin, Jetpack Compose, and Material 3.

---

## Quick Links

- **Latest Release (APK):** [KeyScribe Releases (`debug-latest`)](https://github.com/diksprmn60-netizen/KeyScribe/releases)
- **Published Packages (Maven APK Bundle):** [KeyScribe Packages](https://github.com/diksprmn60-netizen/KeyScribe/packages)
- **Project Board (#2):** [KeyScribe Public Testing Project](https://github.com/users/diksprmn60-netizen/projects/2)
- **Auto-Synced Changelog:** [Latest Updates & Changelog](Latest-Updates-and-Changelog)
- **Discussions & Bug Reports:** [Discussions](https://github.com/diksprmn60-netizen/KeyScribe/discussions) · [New Issue](https://github.com/diksprmn60-netizen/KeyScribe/issues/new/choose)

---

## Core Features

| Area | Highlights |
| :--- | :--- |
| **Quick Text Snippets / Macros** | Plain & prefix triggers (`/sig`, `;mail`, `omw`), multi-line expansions up to 1,000 chars, categories, usage tracking, dynamic `{{date}}`/`{{time}}`/`{{day}}`/`{{datetime}}`/`{{clipboard}}` variables, 1-tap Undo, and in-keyboard **Clips \| Macros** picker + creator |
| **Voice Dictation (ID & EN)** | On-device Indonesian (`id-ID`) and English (`en-US`) built-in with bilingual spoken commands (`Baris baru`, `Hapus kata`, `Titik`, `Koma`, `Kirim`) plus downloadable offline language packs |
| **Offline Math Solver** | Taller resizable dot-grid canvas (`120..360.dp`, drag handle + in-place expand mode), zig-zag **scribble-to-erase** with Undo snapshot, persisted **Auto-Clear** toggle, diagonal `×` vs orthogonal `+` stroke cross-check, and step-by-step **PEMDAS/BODMAS** reductions |
| **Keyboard Layout Studio** | Drag-and-drop & pinch/drag resizing with separate saved **Portrait** and **Landscape** dimension profiles, Gboard-compact landscape mode, and EN/ID JSON UI language packs |
| **Precision Trackpad** | Swipe cursor control with `Char` / `Word` / `Line` stepping, selection mode, speed presets, and Spacebar scrub |
| **ML Kit Document Scanner** | In-keyboard scanner + zero-permission Photo Picker OCR fallback with PDF/DOCX export & redaction |
| **Smart Clipboard History** | Slide-up Clipboard History Drawer over the keyboard with **Pinned**, **Recent**, and **Templates** tabs, search, quick-add composers, starter macro packs, and persistent Quick Paste prompter |
| **Contextual Expressions** | Real-time emoji, kaomoji, and sticker predictions across **50 expression packs** (incl. 6 new Telegram/WhatsApp/LINE-style die-cut packs + Indonesian Nano Banana GIF stickers) |
| **Offline EN↔ID Translator** | Inline keyboard longest-match phrase & word translator (`AUTO`, `EN→ID`, `ID→EN`) with `From Field`, `Insert`, and `Replace` |
| **Vault Encryption & Backup** | AndroidKeyStore AES-256-GCM clipboard/history encryption + passphrase-encrypted `.ksb` backup & restore |
| **Desktop Notch HUD** | Floating camera-cutout Dynamic Island overlay with quick actions, toggles, and status strip |
| **Wireless Controller** | Bluetooth HID & Wi-Fi LAN trackpad, numpad, keyboard, dual-stick joypad, and Smart TV D-Pad |

---

## Documentation Index

- **[Complete Feature Gallery](Feature-Gallery)** — Full screenshots, animated GIFs & sticker sheets for every feature
- **[Home](Home)** — Wiki landing overview
- **[Latest Updates & Changelog](Latest-Updates-and-Changelog)** — Auto-synced commits, fixes, and CI verification
- **[Getting Started & Permissions](Getting-Started-and-Permissions)** — Install guide & IME setup
- **[Desktop Notch HUD](Desktop-Notch-HUD)** — Floating overlay & cutout guide
- **[Wireless Controller & Receiver](Wireless-Controller-and-Receiver)** — Pairing with Laptop & Smart TV
- **[Scanner, OCR & 50 Expression Packs](Scanner-OCR-and-Expression-Packs)** — Document scanning, media vault & die-cut sticker packs
- **[Testing Matrix & Feedback](Testing-Matrix-and-Feedback)** — Device QA checklist
- **[Disclosure & Limitations](Disclosure-and-Limitations)** — Honest build & signing caveats

<!-- keyscribe-wiki-auto-snapshot -->
