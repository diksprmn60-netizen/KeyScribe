# Versioning Policy

KeyScribe uses **Semantic Versioning (SemVer)** for user-facing releases and Android's monotonically increasing `versionCode` for install/update ordering.

## Current baseline

- Product version: `1.3.0`
- Android release `versionName`: `1.3.0`
- Android debug `versionName`: `1.3.0-debug` (Gradle `versionNameSuffix`)
- Android `versionCode`: `4`
- Release status: active development build (`1.3.0`); pending device QA and release signing.

The canonical human-readable version is stored in the root `VERSION` file. It must match `versionName` in `app/build.gradle.kts`.

## SemVer rules

Format: `MAJOR.MINOR.PATCH`

- **MAJOR**: incompatible behavior, data format, or API change requiring migration or user action.
- **MINOR**: backward-compatible user-facing feature.
- **PATCH**: backward-compatible bug fix, security fix, or maintenance update.

Pre-release labels may be used during development, for example `1.1.0-beta.1` or `1.1.0-rc.1`. Do not label an untested build as stable.

## Debug build identity

Debug APKs use the same base SemVer as the source tree, with `-debug` appended to Android's package `versionName`. CI packages add a unique run number and short commit SHA to the APK filename and artifact name, and include a `build-info.txt` manifest containing the full SHA, branch/ref, run URL, build timestamp, and signing note.

This separates three concepts:
- Product version (`VERSION` / SemVer): what feature/fix baseline the app represents.
- Android `versionCode`: Android's install/update ordering; it is not a CI build counter.
- CI run number + Git SHA: which exact build execution and source commit produced this debug APK.

Do not increment product SemVer or Android `versionCode` for every CI run. Increment them when preparing a versioned application release. CI run metadata identifies routine development builds.

CI uses an ephemeral debug signing key. A debug APK from a later run may not install as an update over an earlier CI debug APK because their signatures differ; uninstall the previous CI build first. Never use the CI debug key for production release signing.

## What users see in Help / About

- **Product version** is the SemVer release baseline (for example, `1.1.0`).
- **Android version code** is the numeric install/update ordering value; it is not the product version or CI run number.
- **`-debug`** in the displayed Android version identifies a test build, not a separate stable release.
- **Build type** (`debug` or `release`) identifies how that installed app was built. CI artifact names and `build-info.txt` provide the exact run and commit for test builds.

The **Settings Hub** version card, **Guide** tab, and **Update Center** read `versionName`, `versionCode`, `buildType`, and `applicationId` directly from Android's generated `BuildConfig`; do not maintain a second manually typed app version in UI code.

## Android versionCode rules

- Every distributable APK/AAB must have a `versionCode` strictly greater than the last distributed build.
- Never reuse a versionCode, even when a release is withdrawn.
- Increase versionCode for every release candidate that is distributed outside CI testing.
- CI builds that are not distributed may use the branch's current code; do not publish them as a store release.
- Confirm Play Console's existing highest versionCode before publishing. The repository value alone cannot prove the store's current value.

## Required version update procedure

1. Decide whether the change is MAJOR, MINOR, or PATCH using the rules above.
2. Update root `VERSION`.
3. Update `versionName` and increment `versionCode` in `app/build.gradle.kts`.
4. Add a dated entry under `[Unreleased]` or create a release section in `CHANGELOG.md`.
5. Run the version verification script and CI.
6. For a release, create an annotated Git tag using the exact version, prefixed with `v`, e.g. `v1.0.1`.
7. Attach the verified APK/AAB and release notes to the GitHub Release. Never create a release tag before the release candidate has passed its release gates.

## Traceability requirements

Every change must be traceable through:
- a Git commit with a meaningful message;
- a branch dedicated to the change or coherent workstream;
- a pull request describing purpose, scope, risks, tests, and documentation changes;
- a changelog entry for user-visible changes, fixes, security changes, and operational changes;
- test/build evidence and, for releases, a Git tag and release artifact.

Do not silently rewrite or delete published release tags. Correct a bad release by issuing a new version and documenting the correction.
