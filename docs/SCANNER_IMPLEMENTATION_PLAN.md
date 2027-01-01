# Offline Scanner, Translation & Math Implementation Plan

Status: Offline capture, document OCR, QR/barcode decoding, and searchable PDF export are implemented. Offline translation and an integrated offline CAS are planned; handwritten equation-to-LaTeX recognition is not implemented.

## Product decisions

- Scanner features work locally wherever their required on-device model is available.
- Google ML Kit and Android on-device components are the task-specific offline backup for supported capture, OCR, barcode, and recognition tasks. This does not add a Google Cloud AI provider or a general-purpose solver.
- Translation models may be downloaded once with user consent and then used offline. Show download and readiness state before offering offline translation.
- A local CAS is authoritative for supported math operations. Google OCR may provide text input, but ordinary document OCR is not a reliable handwritten-equation parser.
- Gemini is a secondary, optional online assistant, enabled only by the user's Online AI setting and explicit use. It must not be called silently when an offline model or solver is unavailable.
- Preserve the original image. Translation and OCR are derived data; never destructively replace the source capture.

## Current implementation

- Camera capture, photo import, image export, perspective correction, image cleanup, and multi-page scanning are available.
- ML Kit performs on-device Latin document OCR. Additional script and Digital Ink text-recognition packs can be managed separately.
- ML Kit decodes QR codes and supported barcode formats locally.
- OCR line text and normalized bounding boxes are used to produce searchable PDFs with an invisible positioned text layer.
- Gemini-backed math interpretation, document cleanup, and voice polishing are optional online features. No CAS is currently integrated into the math provider router.

## Target on-device pipeline

    Camera / photo picker
          |
          v
    Preserve original + normalize page
          |
          +--> ML Kit OCR --> editable text + positioned OCR layer
          |
          +--> ML Kit barcode decoder --> typed result + safe action preview
          |
          +--> optional local translation model --> translated blocks / overlay
          |
          +--> equation recognition or editable equation --> local CAS
          |
          v
    Image, searchable PDF, OCR text, translation, or math result

Keep the pipeline modular: failure in translation or math must not prevent image saving, OCR text export, or barcode results.

## Phased work

### Phase 1 — Scanner baseline and user flow

- Keep photo capture/import and document scanning as distinct clear actions while sharing the same page-review and export flow.
- Make OCR, QR/barcode, and image-only processing independently selectable.
- Show which results are local and which optional actions would use an online service.

### Phase 2 — Offline Indonesian/English translation

- Add an on-device translation adapter for `id` and `en`; verify supported direction and quality on the chosen Android library/runtime before shipping.
- Add explicit model download, installed/download-needed/error states, and a model version record.
- Translate recognized OCR blocks rather than sending camera images to a cloud API.
- Offer original/translated text and a non-destructive overlay; preserve original page pixels and OCR coordinates.
- Verify translation with networking disabled after model installation. Do not silently substitute Gemini when a model is missing.

### Phase 3 — Offline math solving

- Validate Symja's Android/JVM compatibility, dependency licenses, runtime size, and performance against KeyScribe's current toolchain before selecting it as the built-in CAS.
- Implement a concrete `MathSolverProvider` and wire it through `MathSolverRouter`.
- OCR printed equations where practical, normalize them, and show an editable equation before solving.
- Treat handwritten equation-to-LaTeX recognition as a separate capability requiring a math-specific recognizer; ML Kit Digital Ink text recognition is not a math formula parser.
- Report unsupported or ambiguous expressions explicitly. Keep Gemini as an explicitly invoked online explanation/interpretation option, never a silent solver fallback.

### Phase 4 — Camera live feedback and quality

- Throttle OCR/barcode work on camera frames, avoid blocking preview, and expose scan progress and cancellation.
- For translation overlays, track recognized blocks across nearby frames and avoid flicker; allow capture-and-translate as a lower-cost mode.
- Measure latency, memory, battery, model storage, and accuracy on representative phones and tablets.

### Phase 5 — Release verification

- Test capture, image-only export, OCR text, searchable PDF selection/search, QR/barcode actions, translation, and math independently.
- Run all offline acceptance tests in airplane mode, including cold app restart after model download.
- Test missing, downloading, corrupt, and unsupported model states with explicit user-facing errors.
- Confirm no image or text is uploaded when Online AI is disabled; test Gemini only after explicit enablement and user action.
- Record model versions, dependency licenses, APK size change, and device/API coverage in release notes.

## Acceptance criteria

- Saving a photo as an image works without any ML model or network access.
- Installed OCR and barcode paths remain usable offline.
- Downloaded translation models continue working offline for supported language directions.
- Searchable PDF retains its page image and exposes selectable/searchable OCR text without changing the source image.
- Math results come from a validated local solver for declared capabilities; invalid or uncertain OCR is editable and never treated as a confirmed expression.
- Gemini is never required for scanner, OCR, barcode, translation, or supported local math operations.
- Every provider reports availability and failure clearly; no network fallback occurs without explicit consent.

## Related implementation

- `app/src/main/java/com/example/ai/DocumentOcrHelper.kt`
- `app/src/main/java/com/example/scanner/BarcodeScannerHelper.kt`
- `app/src/main/java/com/example/scanner/PdfSecurityAndWriter.kt`
- `app/src/main/java/com/example/math/MathSolverProvider.kt`
- `app/src/main/java/com/example/math/MathSolverRouter.kt`
- `docs/MATH_SOLVER_DESIGN.md`
