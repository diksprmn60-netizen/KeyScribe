# On-demand Language Packs

KeyScribe uses a selective model strategy so the APK does not contain every language model.

## OCR scripts

OCR uses the **unbundled Google Play services ML Kit clients**. The small client libraries are packaged in the APK, while recognition model payloads are installed by Google Play services when the user requests a script. The current catalog is:

- Latin — Indonesian, English and other Latin-script text.
- Chinese — Chinese script.
- Devanagari — Hindi and other Devanagari-script text.
- Japanese.
- Korean.

The Settings screen exposes individual download status and an independent default-script selection. The selected script is used by Smart Scanner and the AI Studio photo-import OCR path. If a model is not yet present, OCR requests installation of only that selected script before recognition. First installation requires internet access and working Google Play services; after installation, recognition runs on-device.

Google documents approximately **260 KB app-size impact per script architecture** for unbundled text-recognition clients, compared with approximately **4 MB per script per architecture** for bundled clients. Actual APK size must still be measured from the release artifact.

Google Play services owns these OCR model files. KeyScribe can request installation and check availability, but does not directly control their deletion or storage quota.

## Handwriting / Digital Ink

Digital Ink models are dynamically downloaded using ML Kit `RemoteModelManager`. KeyScribe lets the user enter a BCP-47 language tag, validates availability through ML Kit, and downloads only that language. Google documents approximately **20 MB per language**. Models are stored in app-specific model storage, not inside the APK, and recognition is on-device after download.

The default tag remains Indonesian (`id`). Unsupported tags or unavailable models must fail visibly; do not silently substitute English. The active language is persisted only after a successful model download.

## Voice dictation

Voice recognition uses Android's `SpeechRecognizer`. KeyScribe can request an on-device model download for the selected locale where the Android speech service exposes that capability. The OS/provider owns the actual model download, storage and deletion. Availability varies by Android version, installed speech provider, device and locale; a catalog entry does not guarantee offline support.

## User experience and constraints

- Do not bulk-download every language.
- Show the selected script/language and whether its model is ready.
- Do not start OCR using a script whose model installation failed.
- Explain that the first download needs internet; recognition is on-device once the model is installed.
- Google Play services is required for unbundled ML Kit OCR. Devices without compatible Play services may not support this OCR path.
- Model sizes are estimates from provider documentation, not measured KeyScribe download sizes.
- Add more OCR scripts only when ML Kit provides an unbundled client and the feature is covered by tests.

## Official references

- [ML Kit Text Recognition v2 for Android](https://developers.google.com/ml-kit/vision/text-recognition/v2/android)
- [ML Kit model installation paths](https://developers.google.com/ml-kit/tips/installation-paths)
- [ML Kit Digital Ink Recognition for Android](https://developers.google.com/ml-kit/vision/digital-ink-recognition/android)
- [Android ModuleInstall APIs](https://developers.google.com/android/guides/module-install-apis)
