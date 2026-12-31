# KeyScribe static audit and remediation register

Audit target: `diksprmn60-netizen/KeyScribe`  
Audit branch: `audit/keyscribe-remediation`  
Baseline: repository `main` at the start of this remediation  
Method: source/configuration review plus GitHub Actions CI execution; no emulator, physical-device, or penetration testing has been completed.

## Executive assessment

KeyScribe is a native Android IME built with Kotlin and Jetpack Compose. Its application data is primarily local (Room/SQLite, DataStore and app-private files), while selected AI features call Firebase AI from the client. It is not a conventional client/server application with a separately deployed application backend.

The repository was not ready for a reproducible build from a clean checkout: the Gradle distribution properties existed, but the wrapper scripts and wrapper JAR were absent; the debug build configuration also expected a root-level `debug.keystore`, which is ignored and absent from source control. Firebase configuration is also intentionally absent from source control. These are distinct concerns: a build may compile without Firebase configuration because the Google Services plugin is configured to warn, but that does not demonstrate Firebase runtime functionality.

## Findings

| ID | Area | Severity | Finding | Status |
|---|---|---:|---|---|
| KS-001 | Build / pipeline | High | Gradle wrapper scripts and wrapper JAR are absent, so a clean checkout cannot use the standard `./gradlew` workflow. | CI workaround added; wrapper still outstanding |
| KS-002 | Build / signing | High | Debug signing points to root `debug.keystore`, which is absent and ignored by Git. | CI now generates an ephemeral debug key |
| KS-003 | Firebase configuration | High | `app/google-services.json` is absent/ignored and missing-config behavior is WARN. A successful compile does not prove Firebase initialization. | CI secret injection documented; device verification outstanding |
| KS-004 | Clipboard Vault | High | URI import used provider-reported size for total quota checks; providers can return no size or inaccurate size. The copied byte count was not included in the aggregate quota decision. | Fixed to enforce aggregate quota using actual copied bytes |
| KS-005 | Clipboard Vault | High | Downloaded media used `max(configuredLimit, incomingSize)`, allowing a single item to raise the configured total vault limit. | Fixed; configured limit is now enforced |
| KS-006 | Clipboard Vault | Medium | The previous quota-pruning path could evict all unpinned items even when pinned items meant the incoming item still could not fit. | Fixed by checking reclaimable bytes before eviction |
| KS-007 | Data protection | High | Room/SQLite and Vault files are app-private but are not application-level encrypted in the reviewed implementation. Android sandboxing and disabled backup are useful controls, but they are not equivalent to encryption at rest. | Open; requires threat-model and migration design |
| KS-008 | AI / privacy | High | Firebase AI requests are initiated directly by the Android client. App Check is an abuse signal/integrity control, not a substitute for user authorization, server-side quotas, or sensitive-data governance. | Open; review Firebase project enforcement and user disclosure |
| KS-009 | Test coverage | High | Existing tests do not provide meaningful regression coverage for IME lifecycle, password/incognito handling, clipboard quota, media handling, overlays, capture, scanner, or AI failure paths. | Open |
| KS-010 | UX / input workflow | Medium | IME behavior is highly dependent on host editor implementations and Android versions; static Compose/source inspection cannot validate cursor movement, selection, insets, keyboard resizing, hardware-keyboard mode, or touch targets. | Open; device matrix required |
| KS-011 | Input editing | Low | Word deletion reads a bounded context window (48 characters) before the cursor; a very long unbroken token may not be deleted as one complete word. | Open; add expected-behavior test and decide product semantics |
| KS-012 | Media downloader | Medium | Host validation followed by a separate network connection may be susceptible to DNS rebinding/re-resolution differences unless the resolved address is pinned and revalidated at connection time. This is a review concern, not a confirmed exploit. | Open; security test required |
| KS-013 | CI / Android SDK | High | `android-actions/setup-android@v3` inherited a request for the retired SDK package `tools`; `sdkmanager` returned `Failed to find package 'tools'`, stopping CI before Gradle tests/build. | Fixed; subsequent PR CI completed successfully |
| KS-014 | CI / Actions runtime | Low | Workflow dependencies targeted Node.js 20 and emitted deprecation warnings; `setup-java@v4` was also deprecated. | Fixed by upgrading workflow actions |
| KS-015 | CI / Android SDK | High | Workflow requested `platforms;android-37`, but Google publishes API 37 as `platforms;android-37.0`; SDK Manager could not find the requested package and stopped the job before Gradle. | Fixed; subsequent PR CI completed successfully |
| KS-016 | CI / Unit tests | Medium | `ExampleRobolectricTest` requested Android API 36 while CI uses JDK 17. Robolectric requires JDK 21 for API 36, so the test failed in `DefaultSdkProvider.verifySupportedSdk` before executing its assertion. | Fixed by configuring this generic resource test for API 35; subsequent PR CI completed successfully |
| KS-017 | Build traceability | Medium | Debug APK artifact naming did not expose product SemVer, CI run number, or source commit as a readable filename; Android package metadata did not distinguish debug from release. | Version suffix, versioned filename, and build-info manifest implemented; CI rerun pending |

## Positive controls observed

- Android application backup is disabled in the manifest.
- The IME identifies password editor fields and suppresses selected UI behaviors for those fields.
- Online AI behavior is disabled by default in the reviewed settings flow.
- Direct media downloads have HTTPS validation, redirect limits, and size limits in the reviewed implementation.
- The app uses app-private storage for Vault files and a non-exported FileProvider.

These controls should be regression-tested; static inspection does not establish that every feature path consistently respects them.

## Remediation already committed on this branch

1. Added `.github/workflows/android-ci.yml` to install JDK/Gradle/Android SDK, run unit tests, package a debug APK, and publish the APK as a workflow artifact.
2. Upgraded workflow actions to Node.js 24-compatible releases: `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `android-actions/setup-android@v4`, and `actions/upload-artifact@v7`.
3. CI installs the explicitly versioned Android SDK package `platforms;android-37.0`; API 37 is not published under the package name `platforms;android-37`.
4. Changed the generic Robolectric resource test from API 36 to API 35 because CI uses JDK 17; Robolectric API 36 requires JDK 21.
5. CI generates a disposable debug keystore in the runner. No signing key is committed.
6. CI accepts Firebase configuration from the optional Actions secret `GOOGLE_SERVICES_JSON`; it does not print the secret.
7. Added `docs/BUILDING.md` documenting local build prerequisites, Firebase setup, debug APK identity, and release-signing boundaries.
8. Fixed Clipboard Vault total quota enforcement to use actual imported URI bytes, respect the configured aggregate limit for downloaded media, and avoid deleting existing unpinned data when the remaining pinned data still makes the incoming item impossible to fit.
9. Debug APKs now carry Android `versionName` suffix `-debug`; CI names the APK using SemVer, run number, and short commit SHA, and uploads `build-info.txt` with full traceability metadata.

## Required next phases

### Phase A — Build reproducibility
- Add and verify the official Gradle wrapper files (scripts and wrapper JAR), or formally keep a pinned non-wrapper CI build and document the local toolchain.
- Re-run CI after the debug APK version-identity changes.
- Validate that the CI artifact is installable on a real Android device.

### Phase B — Data integrity and privacy
- Design encryption-at-rest for Vault files and sensitive database fields, including key management and migration behavior.
- Verify cleanup of partial files on import/download exceptions.
- Review backup, logging, clipboard, notifications, crash reporting, and exported components for accidental sensitive-data disclosure.
- Verify all AI/network actions are blocked in password and incognito contexts, not merely the main keyboard panel.

### Phase C — Functional regression
- Add tests for quota edge cases, pinned-item behavior, file import streams with unknown sizes, interrupted imports, and media cleanup.
- Add IME tests for password/incognito fields, selection/cursor behavior, long-word deletion, editor actions, external keyboards, and host app compatibility.
- Add instrumentation/manual test evidence for camera/scanner, screen capture, overlays, permissions, rotation, and Android lifecycle.

### Phase D — Release readiness
- Confirm Firebase production App Check provider/site key, API restrictions, quotas, billing alerts, and abuse monitoring.
- Confirm release keystore ownership, alias, Play App Signing configuration, versioning, and signing credentials stored only in protected secrets.
- Build and verify a signed release APK/AAB only after the preceding gates pass.

## Validation status and limitations

- The branch and draft pull request exist.
- Earlier GitHub Actions PR run `52894602487` completed successfully: version check, unit tests, debug APK build, and artifact upload all passed.
- The latest debug APK version-identity changes have not yet been validated by a subsequent CI run.
- The CI artifact is a debug build signed with an ephemeral key; it has not yet been installed and tested on a physical device.
- This is a source-level audit register plus CI evidence, not a penetration-test report or final release approval.
