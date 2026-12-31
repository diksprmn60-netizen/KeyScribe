# KeyScribe Tool Capability & Limits Register

**Baseline:** `main` after Math Solver Foundation merge (2026-12-31)  
**Audit type:** static source/configuration review. Runtime behavior, device compatibility and actual file-size ceilings still require device testing.

This register distinguishes hard-coded application limits from Android/provider-dependent behavior. A feature being present in source code does not mean it is fully operational on every device.

## 1. Platform and package

| Item | Current implementation | Limitation / validation |
|---|---|---|
| Android minimum | `minSdk 24` (Android 7.0) | Device/vendor behavior may differ. |
| Target / compile SDK | target SDK 37; compile SDK 37 | Recheck Play policy and behavior before publishing. |
| Java bytecode | Java 11 source/target compatibility | Do not assume libraries requiring newer runtimes can be added without compatibility review. |
| Release optimization | R8/minification disabled in release build | Release APK may be larger than necessary. Measure before deciding on optimization. |
| APK maximum | No app-defined maximum APK size found | There is no single project-level APK cap in source. Actual APK/AAB size depends on ABI, resources, native libraries and packaging. Record measured universal/split APK and installed size per release. |
| Firebase | Optional build configuration; Google Services plugin skipped if `app/google-services.json` is absent | Firebase-backed AI/cloud functions are unavailable until a valid Firebase project/configuration and required credentials are supplied. |
| Permissions | Camera, microphone, internet, media projection, notifications; overlay permission is optional | Camera/mic/capture/overlay need runtime/system consent. Overlay is not required for core IME. |

## 2. File and storage limits

| Tool / operation | Verified limit or format | Notes |
|---|---|---|
| Clipboard Vault: imported non-video file | **25 MiB per item** | Hard-coded copy limit. |
| Clipboard Vault: video import/download | **100 MiB per item** | Hard-coded safety cap for video. |
| Direct media downloader: image/GIF | **25 MiB** | Direct HTTPS URL only. |
| Direct media downloader: video | **100 MiB** | Direct HTTPS URL only; no DRM or platform scraping. |
| Total Vault quota | Default **250 MiB**; configurable **50–2,000 MiB** | Quota is aggregate, not a per-file allowance. |
| Direct media protocols | HTTPS only | HTTP, local/private-network destinations and invalid URLs are rejected; redirect limit is 4. |
| Download MIME/extensions | Image: JPEG, PNG, GIF, WebP. Video: MP4, WebM, QuickTime/MOV recognized by extension/MIME handling | Actual acceptance depends on MIME sniffing and Android media decoder support. This is not a promise that every codec/container variant works. |
| Share/import intent | Text, image and generic `*/*` share intents declared | Generic share intent does not mean every file type is parsed, previewed or OCR-supported. |
| PDF | Scanner exports multi-page PDF | PDF is an output format. A general-purpose PDF document import/OCR pipeline is not established by the inspected OCR helper, which accepts image URIs. |
| OCR bitmap sampling helper | Maximum decoded image side defaults to **1,280 px** | Sampling reduces memory use and can reduce fine-print OCR accuracy. This helper's default does not prove every scanner path uses it. |
| Scan page count / PDF page count | No explicit application page-count ceiling found in inspected scanner/export path | Practical ceiling is device memory, processing time and available storage; needs stress testing. |

## 3. Language support

### Voice dictation

The app's curated language selector currently lists 12 tags:

- English (US) `en-US`
- English (UK) `en-GB`
- Indonesian `id-ID`
- Spanish `es-ES`
- French `fr-FR`
- German `de-DE`
- Japanese `ja-JP`
- Korean `ko-KR`
- Chinese (Simplified) `zh-CN`
- Arabic `ar-SA`
- Portuguese (Brazil) `pt-BR`
- Hindi `hi-IN`

**Important:** this is the app's selectable catalog, not a guarantee that all 12 languages are installed or supported offline. Availability is supplied by Android's speech recognition service/device. Offline pack status checks use Android 13+ APIs; on older Android versions the pack is system-managed. If on-device recognition is unavailable, the engine may use the regular system recognizer, which can require network access. The app does not bundle its own production ASR model in the inspected implementation.

### Handwriting / Digital Ink

- Settings default language tag: `id` (Indonesian).
- Digital Ink model is fetched from ML Kit on demand; it is not guaranteed to be preinstalled in the APK.
- A language is supported only if ML Kit returns a Digital Ink model identifier and the model can be downloaded.
- Model download requires network access initially; recognition can then run with the downloaded model.
- Source-level inconsistency to verify: `HandwritingRecognizer.recognizeStrokes()` declares a default argument of `en-US`, while settings default to `id`. Confirm every call site passes the selected setting; otherwise Indonesian may not actually be used in that path.

### Document OCR

- Current `DocumentOcrHelper` uses ML Kit `TextRecognition` with `TextRecognizerOptions.DEFAULT_OPTIONS` (Latin script recognizer).
- Do **not** advertise universal multilingual OCR based on this implementation. Non-Latin scripts (for example Arabic, Chinese, Japanese, Korean, Devanagari) are not established as supported by this OCR path.
- OCR is image-based in the inspected helper; direct PDF text extraction is not implemented there.
- OCR quality depends on image resolution, focus, contrast, skew, handwriting, language/script and layout. Handwriting recognition is a separate Digital Ink feature, not general OCR for arbitrary photographed handwriting.

## 4. Tool-by-tool capability register

| Tool | Current verified capability | Known limitation / status |
|---|---|---|
| Core keyboard / IME | Android IME; text entry and editor actions | Behavior depends on target app's InputConnection/editor implementation. Password and sensitive fields may restrict features. |
| Trackpad | In-keyboard caret movement, selection and edit actions | Not a system-wide mouse. No AccessibilityService/system pointer. Some editor actions depend on target app support. |
| Voice dictation | Android SpeechRecognizer; partial/final results and voice commands | Device/service-dependent language and offline availability; no bundled ASR model verified. |
| Handwriting / Digital Ink | Stroke recognition through ML Kit downloadable model | Language/model availability varies; model must be downloaded; call-site default language needs verification. |
| Document OCR | ML Kit Latin text recognition from image URI(s) | Latin-script path only; no verified PDF text extraction or universal multilingual OCR. |
| Smart Scanner | Camera/gallery capture, page review, crop/rotate/filter, multi-page PDF export; QR/barcode scanning | Page-count and maximum source-image dimensions are not explicitly capped in inspected source; stress test required. |
| QR / barcode | QR, EAN-8/13, UPC-A/E, Code 128/39/93, PDF417, DataMatrix, Aztec, Codabar | Recognition depends on focus, image quality, symbol size and camera. No guarantee for every damaged/low-contrast code. |
| Math Solver | Input normalization (max **512 characters**) and provider-neutral capability router | **Not a functioning CAS solver yet.** No concrete solver provider and no wired solver UI were verified after PR #2. Do not claim equation solving is offline or fully implemented. |
| Math adapter timeout | Default **10 seconds**; configurable **100 ms–120 seconds** | Timeout is only the router execution guard; it does not create a solver provider or guarantee a result. |
| Clipboard Vault | Text, image, video and file records; local storage and folders | 25 MiB non-video / 100 MiB video per-item caps; default aggregate quota 250 MiB. |
| Direct media downloader | Direct HTTPS image/GIF/video download into Vault | No DRM, social-platform scraping or authenticated streaming workflow. 25/100 MiB caps. |
| Media-to-sticker converter | Image/GIF conversion and video-frame/GIF conversion paths | Output/codec behavior depends on source decoder; verify duration/frame limits and memory under stress. |
| Expression packs | Catalog of 30 packs; downloaded individually; custom packs supported by data model | Packs consume additional storage; no single overall downloaded-pack size ceiling was identified in this pass. |
| History | Room-backed history categories for math, scan OCR, handwriting, voice transcript and pinned clipboard | Retention/maximum history count requires separate review; do not infer unlimited storage. |
| Update Center | Local checks for app/database/model/tool status; optional HTTPS remote JSON manifest | Remote update feed is optional and not a general in-app auto-updater for every third-party model. |
| Gemini / online AI | Document cleanup and AI math/vision/text paths via Firebase AI SDK | Requires valid Firebase setup, network, provider availability and quota. Primary/fallback request timeouts are 25s/35s. Not offline. |
| Floating mini-window | Optional cross-app floating Voice/Math mini-window | Requires user-granted overlay permission; Android/vendor background restrictions may affect it. |
| Screen capture | MediaProjection-based screen capture | Requires system consent for capture session; Android restricts secure/protected content. |

## 5. Limits that remain unknown and must not be invented

The following do not have a verified hard ceiling in the inspected source and need measurement or additional code review:

1. Maximum OCR pages per batch and maximum image file size/dimensions accepted end-to-end.
2. Maximum PDF pages and output PDF size before memory/storage failure.
3. Maximum voice dictation duration, transcript length and supported punctuation/command coverage by language.
4. Exact offline speech language availability on each tested Android/device combination.
5. Complete Digital Ink language/model matrix and download size per model.
6. Maximum Math Solver input complexity beyond the 512-character guard; no actual solver provider exists yet.
7. Maximum number/size of expression packs, history rows and clipboard text payload.
8. Maximum video duration, codec/profile, resolution and frame count for sticker conversion.
9. Actual release APK/AAB download size, per-ABI APK size, installed size and runtime memory.
10. Supported Android versions/OEMs for overlay, media projection, camera scanning, IME gestures and background downloads.

## 6. Recommended device validation matrix

Record results with device model, Android version, app commit/version, network state and exact test file.

- File sizes: 1 MiB, just below/at/above 25 MiB, just below/at/above 100 MiB; aggregate Vault quota at 50, 250 and 2,000 MiB.
- Images: JPEG, PNG, GIF, WebP; small text, dense table, skewed page, low light, high-resolution camera photo.
- Documents: 1, 10, 50, 100-page scans; export PDF and reopen in at least two PDF viewers.
- Scripts: Latin Indonesian/English; Arabic, Chinese, Japanese, Korean and Devanagari to confirm/document OCR non-support or any added recognizer.
- Voice: all 12 catalog languages; online vs offline; airplane mode; missing language pack; long dictation; interruptions and app switching.
- Handwriting: Indonesian model, unavailable language, model download interruption, mixed digits/symbols and mathematical notation.
- Media: MP4, WebM, MOV; codec/resolution/duration variation; redirect, expired URL, private-network URL, wrong MIME and oversized file.
- Device behavior: minimum API 24, Android 12, 13, 14, 15/16/17 where available; low-memory device; landscape; split-screen; permission denied/revoked.

## 7. Release documentation rule

For every future release, update this register with:
- measured APK/AAB and installed size (include ABI and build variant);
- actual file and page limits validated on device;
- language/model availability tested, separated into online and offline;
- known unsupported formats/codecs/scripts;
- test device/Android version and test evidence.

Never convert a catalog entry, SDK capability or theoretical format into a user-facing support claim without an end-to-end test.
