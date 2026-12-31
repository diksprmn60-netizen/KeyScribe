# Changelog

All notable changes to KeyScribe are documented here. This project follows [Semantic Versioning](docs/VERSIONING.md).

## [Unreleased]

### Added
- Add selective on-demand OCR script packs via Google Play services (Latin, Chinese, Devanagari, Japanese, Korean), with a persistent default script used by Smart Scanner and photo import.
- Add user-selected Digital Ink language tags with download-before-activation behavior; keep speech models under Android SpeechRecognizer provider control.
- Document model storage, first-download requirements, APK-size trade-offs and provider limitations in `docs/ON_DEMAND_LANGUAGE_PACKS.md`.

### Changed
- Replace bundled ML Kit Latin OCR with the unbundled Google Play services client to keep OCR model payloads out of the APK.

### Fixed
- Removed redundant nullable safe calls in voice recognizer cleanup and an unnecessary connection fallback in the media downloader.
- Replaced deprecated directional Compose icons with their AutoMirrored equivalents.

### Fixed
- Enforce Clipboard Vault aggregate quota using actual copied URI bytes.
- Prevent downloaded media from bypassing the configured total Vault quota.
- Avoid evicting existing unpinned Vault entries when pinned data means the incoming item still cannot fit.
- Correct the CI Android SDK package identifier: API 37 is installed as `platforms;android-37.0`, not `platforms;android-37`.
- Run the generic Robolectric resource test against Android API 35, which is compatible with the CI JDK 17; API 36 Robolectric tests require JDK 21.

### Added
- Provider-neutral Math Solver adapter contract, capability-based routing, bounded requests, execution timeout, and provider failure-mode tests; no CAS engine is bundled yet.
- Math Solver adapter integration and licensing guide; MIT is the intended license for original KeyScribe code, pending repository LICENSE metadata finalization.
- Optional MaxMath user-provided engine policy and preparation guide; MaxMath is not a default APK dependency.
- Math Solver source register with upstream repository, build, architecture and license references.
- Full Math Solver technical design, phased implementation plan, and preliminary third-party license audit.
- Bounded Unicode math-input normalization with unit tests for operators, superscripts, and invalid input.
- Indonesian Digital Ink text-recognition default (id); unavailable Indonesian models no longer silently fall back to English.
- GitHub Actions validation triggers for feature branches and pull requests targeting audit branches.
- GitHub Actions workflow for Android unit tests and debug APK packaging.
- Explicitly request only the available `platform-tools` package during SDK setup; the retired Google SDK `tools` package is no longer requested.
- Upgrade GitHub Actions dependencies to Node.js 24-compatible releases: checkout v7, setup-java v6, setup-gradle v6, setup-android v4, and upload-artifact v7.
- Clipboard Vault quota policy unit tests.
- Build instructions, static audit register, versioning policy, and development workflow documentation.
- Debug APK version identity: Android package metadata uses the `-debug` version suffix; CI APK filename includes SemVer, CI run number, and short Git commit; artifact includes a build-info manifest.

### Security
- CI generates a temporary debug signing key; no signing key is committed.
- Firebase configuration can be injected using a protected GitHub Actions secret.

## [1.0.0] - Development baseline

- Initial repository version baseline. This entry does not imply production release approval or completion of device QA.
