# Changelog

All notable changes to KeyScribe are documented here. This project follows [Semantic Versioning](docs/VERSIONING.md).

## [Unreleased]

### Added
- Floating, repositionable in-keyboard trackpad with persistent width/height controls and adjustable cursor sensitivity.
- Trackpad gesture controls for caret movement, selection, two-finger editor navigation, and Copy/Cut/Paste/Select All context actions; no system-wide pointer or Accessibility Service.

### Changed
- Removed the virtual mouse cursor graphic and pointer settings; trackpad interaction now provides touch feedback only.

### Fixed
- Enforce Clipboard Vault aggregate quota using actual copied URI bytes.
- Prevent downloaded media from bypassing the configured total Vault quota.
- Avoid evicting existing unpinned Vault entries when pinned data means the incoming item still cannot fit.
- Correct the CI Android SDK package identifier: API 37 is installed as `platforms;android-37.0`, not `platforms;android-37`.
- Run the generic Robolectric resource test against Android API 35, which is compatible with the CI JDK 17; API 36 Robolectric tests require JDK 21.

### Added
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
